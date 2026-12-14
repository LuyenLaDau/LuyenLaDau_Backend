package com.luyenladau.domain.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.luyenladau.common.dto.request.auth.*;
import com.luyenladau.common.enums.*;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.*;
import com.luyenladau.domain.auth.entity.AccountEmailJob.Purpose;
import com.luyenladau.domain.auth.repository.*;
import com.luyenladau.domain.auth.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.*;
import java.time.Instant;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest(properties={"spring.datasource.url=jdbc:h2:mem:accounts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop", "jwt.secret=c3VwZXItc2VjcmV0LXRlc3Qta2V5LXdpdGgtYXQtbGVhc3QtMzItYnl0ZXM=", "jwt.access-token-expiration-ms=900000", "jwt.refresh-token-expiration-ms=604800000", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=AccountPersistenceTest.Config.class)
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class AccountPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=User.class) @EnableJpaRepositories(basePackageClasses=UserRepository.class)
    @Import({AuthService.class, AccountService.class, RefreshTokenService.class, JwtService.class, AccountEmailDelivery.class, AccountEmailPublisher.class, PasswordResetOtp.class})
    static class Config { @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(4); } }
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository tokens;
    @Autowired AccountEmailJobRepository jobs;
    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired AccountEmailDelivery delivery;
    @Autowired AccountEmailPublisher publisher;
    @MockBean RabbitTemplate rabbit;
    @Autowired JwtService jwt;
    @Autowired PasswordEncoder encoder;
    @org.springframework.boot.test.mock.mockito.SpyBean PasswordResetOtp resetOtp;
    @MockBean GoogleOAuth2Service google;
    @MockBean AccountMailService mail;
    private User user;
    private String deliveredToken;
    @BeforeEach void setup() {
        jobs.deleteAll(); tokens.deleteAll(); users.deleteAll();
        user = users.save(User.builder().email("owner@example.test").username("owner").password(encoder.encode("Password123!"))
                .role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        when(mail.ready()).thenReturn(true);
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        doAnswer(call -> { deliveredToken = call.getArgument(2); return null; }).when(mail).send(anyString(), any(), anyString());
    }
    private LoginRequest login(String password) { return LoginRequest.builder().identifier(" OWNER@example.test ").password(password).build(); }
    private GoogleLoginRequest googleRequest(String password) { return GoogleLoginRequest.builder().idToken("verified-fixture").currentPassword(password).build(); }
    private void googleIdentity(boolean verified, String subject) {
        var payload = new GoogleIdToken.Payload(); payload.setEmail("OWNER@example.test"); payload.setEmailVerified(verified); payload.setSubject(subject);
        payload.set("name", "Tên Người Dùng"); when(google.verifyIdToken(anyString())).thenReturn(payload);
    }
    private void expectCode(ErrorCode code, Runnable action) { assertEquals(code, assertThrows(AppException.class, action::run).getErrorCode()); }
    @Test void emailAndUsernameResolveToTheSameAccountIgnoringCaseAndOuterWhitespace() {
        var byEmail = auth.login(login("Password123!"));
        var byUsername = auth.login(LoginRequest.builder().identifier(" OWNER ").password("Password123!").build());
        assertEquals(user.getId(), byEmail.getUserId());
        assertEquals(byEmail.getUserId(), byUsername.getUserId());
        assertTrue(jwt.isTokenValid(byUsername.getAccessToken(), new AccountPrincipal(user)));
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(LoginRequest.builder().identifier("owner").password("wrong").build()));
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(LoginRequest.builder().identifier("missing").password("Password123!").build()));
    }
    @Test void usernameLoginUsesTheVerifiedEmailForTheOtpChallengeAndNeverRevealsItForWrongPassword() {
        user.setRegistrationPending(true); users.save(user);
        var challenge = assertThrows(EmailVerificationRequiredException.class,
                () -> auth.login(LoginRequest.builder().identifier("OWNER").password("Password123!").build()));
        assertEquals("owner@example.test", challenge.getEmail());
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(LoginRequest.builder().identifier("owner").password("wrong").build()));
        assertEquals(0, tokens.count());
    }
    @Test void registrationAndProfileChangesRejectCaseInsensitiveUsernameCollisions() {
        expectCode(ErrorCode.USERNAME_ALREADY_EXISTS, () -> auth.register(RegisterRequest.builder()
                .username("OWNER").email("other@example.test").password("Password123!").build()));
        var other = users.save(User.builder().username("other").email("other@example.test").build());
        expectCode(ErrorCode.USERNAME_ALREADY_EXISTS, () -> accounts.updateProfile(other.getId(), new AccountRequests.Profile("OwNeR")));
        accounts.updateProfile(user.getId(), new AccountRequests.Profile("Owner"));
        assertEquals(user.getId(), auth.login(LoginRequest.builder().identifier("owner").password("Password123!").build()).getUserId());
    }
    @Test void renamedUsernameReplacesTheOldLoginButEmailRemainsValid() {
        accounts.updateProfile(user.getId(), new AccountRequests.Profile("new_owner"));
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(LoginRequest.builder().identifier("owner").password("Password123!").build()));
        assertEquals(user.getId(), auth.login(LoginRequest.builder().identifier("NEW_OWNER").password("Password123!").build()).getUserId());
        assertEquals(user.getId(), auth.login(login("Password123!")).getUserId());
    }
    @Test void legacyAmbiguousUsernamesAreRejectedInsteadOfChoosingAnArbitraryOwner() {
        users.save(User.builder().username("OWNER").email("other@example.test").password(encoder.encode("Password123!")).build());
        expectCode(ErrorCode.ACCOUNT_IDENTITY_CONFLICT, () -> auth.login(LoginRequest.builder().identifier("owner").password("Password123!").build()));
    }
    @Test void firstGoogleLoginsWithTheSameNameGetDistinctUsernamesAndCanSetPasswords() {
        var firstPayload = new GoogleIdToken.Payload();
        firstPayload.setEmail("first@example.test"); firstPayload.setEmailVerified(true); firstPayload.setSubject("google-first");
        firstPayload.set("name", "Owner");
        when(google.verifyIdToken("first-token")).thenReturn(firstPayload);
        var secondPayload = new GoogleIdToken.Payload();
        secondPayload.setEmail("second@example.test"); secondPayload.setEmailVerified(true); secondPayload.setSubject("google-second");
        secondPayload.set("name", "Owner");
        when(google.verifyIdToken("second-token")).thenReturn(secondPayload);
        var first = auth.googleLogin(GoogleLoginRequest.builder().idToken("first-token").build());
        var second = auth.googleLogin(GoogleLoginRequest.builder().idToken("second-token").build());
        assertNotEquals(first.getUsername().toLowerCase(), second.getUsername().toLowerCase());
        assertNotEquals("owner", first.getUsername().toLowerCase());
        assertTrue(first.getUsername().matches("[a-zA-Z0-9._-]{3,50}"));
        assertFalse(first.getHasPassword()); assertTrue(first.getEmailVerified());
        expectCode(ErrorCode.ACCOUNT_GOOGLE_ONLY, () -> auth.login(LoginRequest.builder().identifier(first.getUsername()).password("Password123!").build()));
        assertEquals(first.getUsername(), auth.googleLogin(GoogleLoginRequest.builder().idToken("first-token").build()).getUsername());
        accounts.changePassword(first.getUserId(), new AccountRequests.ChangePassword(null, "NewPassword123!"));
        assertEquals(first.getUserId(), auth.login(LoginRequest.builder().identifier(first.getUsername()).password("NewPassword123!").build()).getUserId());
        assertEquals(first.getUserId(), auth.login(LoginRequest.builder().identifier(first.getEmail()).password("NewPassword123!").build()).getUserId());
        assertEquals(3, users.count());
    }
    private void deliver(Long id) { delivery.deliver(id, jobs.findById(id).orElseThrow().getRevision()); }
    private void send(Purpose purpose) {
        if (purpose == Purpose.RESET_PASSWORD) accounts.requestPasswordReset(user.getEmail()); else accounts.requestVerification(user.getId());
        deliver(jobs.findAll().getFirst().getId()); assertNotNull(deliveredToken);
    }
    @Test void resetUsesHashedSixDigitOtpAndRevokesOldAccessAndRefresh() {
        var old = auth.login(login("Password123!")); send(Purpose.RESET_PASSWORD);
        var saved = users.findById(user.getId()).orElseThrow();
        assertTrue(deliveredToken.matches("[0-9]{6}"));
        assertTrue(resetOtp.matches(user.getId(), saved.getPasswordResetNonce(), deliveredToken, saved.getPasswordResetHash()));
        assertNotEquals(RecoveryTokens.hash(deliveredToken), saved.getPasswordResetHash());
        assertTrue(saved.getPasswordResetExpiresAt().isBefore(Instant.now().plusSeconds(601)));
        var request = new AccountRequests.ResetPassword(" OWNER@example.test ", deliveredToken, "NewPassword123!"); accounts.resetPassword(request);
        assertNull(users.findById(user.getId()).orElseThrow().getPasswordResetHash());
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(request));
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(login("Password123!")));
        expectCode(ErrorCode.REFRESH_TOKEN_NOT_FOUND, () -> auth.refreshToken(RefreshTokenRequest.builder().refreshToken(old.getRefreshToken()).build()));
        assertFalse(jwt.isTokenValid(old.getAccessToken(), new AccountPrincipal(users.findById(user.getId()).orElseThrow())));
        assertEquals(user.getId(), auth.login(login("NewPassword123!")).getUserId());
    }
    @Test void newRegistrationQueuesOtpAndCannotLoginUntilEmailIsVerified() {
        var response = auth.register(RegisterRequest.builder().email("NewOwner@Example.Test").username("new_owner").password("Password123!").build());
        assertEquals("newowner@example.test", response.email()); assertTrue(response.verificationRequired());
        var pending = users.findByEmail(response.email()).orElseThrow(); assertTrue(pending.isRegistrationPending()); assertFalse(pending.isEmailVerified());
        assertEquals(0, tokens.count());
        expectCode(ErrorCode.EMAIL_VERIFICATION_REQUIRED, () -> auth.login(LoginRequest.builder().identifier(response.email()).password("Password123!").build()));
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.login(LoginRequest.builder().identifier(response.email()).password("wrong").build()));
        assertTrue(jobs.findByUserIdAndPurpose(pending.getId(), Purpose.VERIFY_EMAIL).isPresent());
        deliver(jobs.findByUserIdAndPurpose(pending.getId(), Purpose.VERIFY_EMAIL).orElseThrow().getId());
        assertTrue(deliveredToken.matches("[0-9]{6}"));
        accounts.verifyEmail(new AccountRequests.EmailOtp(response.email(), deliveredToken));
        assertFalse(users.findById(pending.getId()).orElseThrow().isRegistrationPending());
        assertNotNull(auth.login(LoginRequest.builder().identifier(response.email()).password("Password123!").build()).getAccessToken());
        expectCode(ErrorCode.EMAIL_ALREADY_EXISTS, () -> auth.register(RegisterRequest.builder().email("NEWOWNER@example.test").username("other").password("Password123!").build()));
        assertEquals(2, users.count());
    }
    @Test void expiredTokensCannotChangePasswordOrVerifyEmail() {
        send(Purpose.RESET_PASSWORD); var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetExpiresAt(Instant.now().minusSeconds(1)); users.save(saved);
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), deliveredToken, "NewPassword123!")));
        assertTrue(encoder.matches("Password123!", users.findById(user.getId()).orElseThrow().getPassword()));
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), deliveredToken)));
    }
    @Test void concurrentResetConsumesTheTokenOnlyOnce() throws Exception {
        send(Purpose.RESET_PASSWORD); String token = deliveredToken;
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            var one = pool.submit(() -> attemptReset(start, token, "NewPasswordOne1!"));
            var two = pool.submit(() -> attemptReset(start, token, "NewPasswordTwo2!")); start.countDown();
            assertEquals(1, one.get(10, TimeUnit.SECONDS) + two.get(10, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
    private int attemptReset(CountDownLatch start, String token, String password) throws Exception {
        start.await(); try { accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), token, password)); return 1; }
        catch (AppException error) { assertEquals(ErrorCode.INVALID_PASSWORD_RESET_OTP, error.getErrorCode()); return 0; }
    }
    @ParameterizedTest
    @ValueSource(strings = {"owner@gmail.com", "owner@company.test"})
    void verifiedEmailRegistrationCanSignInWithAuthoritativeGoogleWithoutPassword(String email) {
        auth.register(RegisterRequest.builder().username("registered_owner").email(email).password("Password123!").build());
        var local = users.findByEmail(email).orElseThrow();
        String passwordHash = local.getPassword();
        accounts.requestVerificationCode(email);
        deliver(jobs.findAll().getFirst().getId());
        accounts.verifyEmail(new AccountRequests.EmailOtp(email, deliveredToken));
        assertEquals(local.getId(), auth.login(LoginRequest.builder().identifier(email).password("Password123!").build()).getUserId());

        var payload = new GoogleIdToken.Payload();
        payload.setEmail(" " + email.toUpperCase(java.util.Locale.ROOT) + " "); payload.setEmailVerified(true);
        payload.setSubject("registered-google-owner"); payload.set("name", "Different Google Name");
        if (email.endsWith("@company.test")) payload.setHostedDomain("company.test");
        when(google.verifyIdToken(anyString())).thenReturn(payload);
        var session = auth.googleLogin(googleRequest(null));

        assertEquals(local.getId(), session.getUserId()); assertEquals("registered_owner", session.getUsername());
        assertEquals("BOTH", session.getAuthProvider()); assertTrue(session.getHasPassword()); assertTrue(session.getGoogleLinked());
        var saved = users.findById(local.getId()).orElseThrow();
        assertEquals(passwordHash, saved.getPassword()); assertEquals("registered-google-owner", saved.getGoogleId());
        assertEquals(email, saved.getEmail()); assertEquals(2, users.count());
        assertTrue(jwt.isTokenValid(session.getAccessToken(), new AccountPrincipal(saved)));
        assertEquals(local.getId(), auth.googleLogin(googleRequest(null)).getUserId());
        payload.setSubject("different-google-owner");
        expectCode(ErrorCode.GOOGLE_ACCOUNT_CONFLICT, () -> auth.googleLogin(googleRequest(null)));
        assertEquals("registered-google-owner", users.findById(local.getId()).orElseThrow().getGoogleId());
        assertEquals(local.getId(), auth.login(LoginRequest.builder().identifier("registered_owner").password("Password123!").build()).getUserId());
    }
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void unverifiedLocalGmailStillRequiresPasswordProofBeforeGoogleCanLink(boolean pending) {
        user.setEmail("owner@gmail.com"); user.setEmailVerified(false); user.setRegistrationPending(pending); users.save(user);
        var payload = new GoogleIdToken.Payload();
        payload.setEmail("owner@gmail.com"); payload.setEmailVerified(true); payload.setSubject("google-owner");
        when(google.verifyIdToken(anyString())).thenReturn(payload);
        expectCode(ErrorCode.GOOGLE_LINK_REQUIRED, () -> auth.googleLogin(googleRequest(null)));
        var saved = users.findById(user.getId()).orElseThrow();
        assertNull(saved.getGoogleId()); assertFalse(saved.isEmailVerified()); assertEquals(pending, saved.isRegistrationPending());
        assertEquals(0, tokens.count());
    }
    @Test void thirdPartyGoogleEmailRequiresPasswordBeforeLinkingAndKeepsExistingUser() {
        user.setEmailVerified(true); users.save(user);
        googleIdentity(true, "google-owner"); expectCode(ErrorCode.GOOGLE_LINK_REQUIRED, () -> auth.googleLogin(googleRequest(null)));
        assertNull(users.findById(user.getId()).orElseThrow().getGoogleId());
        expectCode(ErrorCode.INVALID_CREDENTIALS, () -> auth.googleLogin(googleRequest("wrong")));
        var linked = auth.googleLogin(googleRequest("Password123!"));
        assertEquals(user.getId(), linked.getUserId()); assertEquals("BOTH", linked.getAuthProvider()); assertTrue(linked.getEmailVerified());
        assertEquals(1, users.count()); assertEquals(user.getId(), auth.login(login("Password123!")).getUserId());
        assertEquals(user.getId(), auth.googleLogin(googleRequest(null)).getUserId());
    }
    @Test void unverifiedGoogleEmailAndDifferentSubjectCannotTakeOverAccount() {
        googleIdentity(false, "unverified"); expectCode(ErrorCode.GOOGLE_AUTH_FAILED, () -> auth.googleLogin(googleRequest("Password123!")));
        user.setGoogleId("original-subject"); user.setAuthProvider(AuthProvider.BOTH); users.save(user);
        googleIdentity(true, "other-subject"); expectCode(ErrorCode.GOOGLE_ACCOUNT_CONFLICT, () -> auth.googleLogin(googleRequest("Password123!")));
        assertEquals("original-subject", users.findById(user.getId()).orElseThrow().getGoogleId());
    }
    @Test void googleOnlyAccountCanSetPasswordByEmailWithoutLosingIdentity() {
        user.setGoogleId("google-owner"); user.setPassword(null); user.setAuthProvider(AuthProvider.GOOGLE); users.save(user);
        expectCode(ErrorCode.PASSWORD_REQUIRED, () -> accounts.unlinkGoogle(user.getId(), new AccountRequests.Password("anything")));
        send(Purpose.RESET_PASSWORD); accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), deliveredToken, "NewPassword123!"));
        var saved = users.findById(user.getId()).orElseThrow(); assertEquals(AuthProvider.BOTH, saved.getAuthProvider()); assertEquals("google-owner", saved.getGoogleId());
        assertEquals(user.getId(), auth.login(login("NewPassword123!")).getUserId()); assertEquals(1, users.count());
    }
    @Test void passwordChangeKeepsCurrentSessionAndInvalidatesEveryOlderSession() {
        var old = auth.login(login("Password123!"));
        expectCode(ErrorCode.PASSWORD_UNCHANGED, () -> accounts.changePassword(user.getId(), new AccountRequests.ChangePassword("Password123!", "Password123!")));
        expectCode(ErrorCode.CURRENT_PASSWORD_INCORRECT, () -> accounts.changePassword(user.getId(), new AccountRequests.ChangePassword("wrong", "NewPassword123!")));
        var current = accounts.changePassword(user.getId(), new AccountRequests.ChangePassword("Password123!", "NewPassword123!"));
        var principal = new AccountPrincipal(users.findById(user.getId()).orElseThrow());
        assertFalse(jwt.isTokenValid(old.getAccessToken(), principal)); assertTrue(jwt.isTokenValid(current.getAccessToken(), principal)); assertEquals(1, tokens.count());
        accounts.logoutAll(user.getId()); assertEquals(0, tokens.count());
        assertFalse(jwt.isTokenValid(current.getAccessToken(), new AccountPrincipal(users.findById(user.getId()).orElseThrow())));
    }
    @Test void logoutAllRevokesPasswordAndGoogleSessionsWithoutAffectingOtherAccountsOrFutureLogins() {
        user.setGoogleId("google-owner"); user.setAuthProvider(AuthProvider.BOTH); users.save(user);
        googleIdentity(true, "google-owner");
        var sessions = java.util.List.of(auth.login(login("Password123!")),
                auth.login(LoginRequest.builder().identifier("owner").password("Password123!").build()),
                auth.googleLogin(googleRequest(null)));
        var other = users.save(User.builder().username("other").email("other@example.test")
                .password(encoder.encode("Password123!")).role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        var otherSession = auth.login(LoginRequest.builder().identifier("other").password("Password123!").build());
        assertEquals(4, tokens.count());

        accounts.logoutAll(user.getId());

        var principal = new AccountPrincipal(users.findById(user.getId()).orElseThrow());
        for (var session : sessions) {
            assertFalse(jwt.isTokenValid(session.getAccessToken(), principal));
            expectCode(ErrorCode.REFRESH_TOKEN_NOT_FOUND, () -> auth.refreshToken(
                    RefreshTokenRequest.builder().refreshToken(session.getRefreshToken()).build()));
        }
        assertEquals(1, tokens.count());
        assertTrue(jwt.isTokenValid(otherSession.getAccessToken(), new AccountPrincipal(other)));
        assertEquals(other.getId(), auth.refreshToken(RefreshTokenRequest.builder().refreshToken(otherSession.getRefreshToken()).build()).getUserId());
        var newSession = auth.login(login("Password123!"));
        assertTrue(jwt.isTokenValid(newSession.getAccessToken(), principal));
        assertEquals(user.getId(), auth.googleLogin(googleRequest(null)).getUserId());
    }
    @Test void authenticatedGoogleOnlyUserCanSetPasswordDirectlyWithoutMail() {
        user.setGoogleId("google-owner"); user.setPassword(null); user.setAuthProvider(AuthProvider.GOOGLE); user.setEmailVerified(true); users.save(user);
        googleIdentity(true, "google-owner"); var old = auth.googleLogin(googleRequest(null));
        accounts.requestPasswordReset(user.getEmail()); assertEquals(1, jobs.count());
        when(mail.ready()).thenReturn(false); doThrow(new AppException(ErrorCode.MAIL_UNAVAILABLE)).when(mail).requireReady();
        var current = accounts.changePassword(user.getId(), new AccountRequests.ChangePassword(null, "NewPassword123!"));
        var saved = users.findById(user.getId()).orElseThrow();
        assertTrue(encoder.matches("NewPassword123!", saved.getPassword())); assertEquals("google-owner", saved.getGoogleId());
        assertEquals(AuthProvider.BOTH, saved.getAuthProvider()); assertTrue(current.getHasPassword()); assertTrue(current.getGoogleLinked());
        assertEquals(0, jobs.count()); assertNull(saved.getPasswordResetHash()); assertEquals(1, tokens.count());
        assertFalse(jwt.isTokenValid(old.getAccessToken(), new AccountPrincipal(saved)));
        assertTrue(jwt.isTokenValid(current.getAccessToken(), new AccountPrincipal(saved)));
        verify(mail, never()).send(anyString(), any(), anyString());
        assertEquals(user.getId(), auth.login(login("NewPassword123!")).getUserId());
    }
    @Test void anAccountWithAPasswordCannotOverwriteItByOmittingTheOldPassword() {
        for (String proof : new String[]{null, "", " ", "wrong"})
            expectCode(ErrorCode.CURRENT_PASSWORD_INCORRECT, () -> accounts.changePassword(user.getId(), new AccountRequests.ChangePassword(proof, "NewPassword123!")));
        var saved = users.findById(user.getId()).orElseThrow(); assertTrue(encoder.matches("Password123!", saved.getPassword()));
        assertEquals(0, saved.getSessionVersion()); assertEquals(0, tokens.count());
    }
    @Test void twoConcurrentFirstPasswordRequestsCannotOverwriteEachOther() throws Exception {
        user.setPassword(null); user.setGoogleId("google-owner"); user.setAuthProvider(AuthProvider.GOOGLE); user.setEmailVerified(true); users.save(user);
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> firstPasswordAttempt(start, "NewPasswordOne1!"));
            var second = pool.submit(() -> firstPasswordAttempt(start, "NewPasswordTwo2!")); start.countDown();
            assertEquals(1, first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
        var saved = users.findById(user.getId()).orElseThrow(); assertEquals(1, saved.getSessionVersion()); assertEquals(1, tokens.count());
        assertEquals(AuthProvider.BOTH, saved.getAuthProvider());
    }
    private int firstPasswordAttempt(CountDownLatch start, String password) throws Exception {
        start.await();
        try { accounts.changePassword(user.getId(), new AccountRequests.ChangePassword(null, password)); return 1; }
        catch (AppException error) { assertEquals(ErrorCode.CURRENT_PASSWORD_INCORRECT, error.getErrorCode()); return 0; }
    }
    @Test void ambiguousLegacyEmailsAreNeverAutomaticallyMatchedOrReset() {
        users.save(User.builder().email("OWNER@example.test").username("legacy_other").password(encoder.encode("Password123!"))
                .role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        expectCode(ErrorCode.ACCOUNT_IDENTITY_CONFLICT, () -> auth.login(login("Password123!")));
        accounts.requestPasswordReset("owner@example.test"); assertEquals(0, jobs.count());
    }
    @Test void unlinkGoogleDoesNotAllowSilentRelinkingByEmail() {
        googleIdentity(true, "google-owner"); auth.googleLogin(googleRequest("Password123!"));
        accounts.unlinkGoogle(user.getId(), new AccountRequests.Password("Password123!"));
        assertNull(users.findById(user.getId()).orElseThrow().getGoogleId());
        expectCode(ErrorCode.GOOGLE_LINK_REQUIRED, () -> auth.googleLogin(googleRequest(null)));
    }
    @Test void verificationIsOneTimeAndResetRequestsArePrivateAndThrottledPerUser() {
        accounts.requestPasswordReset("missing@example.test"); assertEquals(0, jobs.count());
        accounts.requestPasswordReset(user.getEmail()); accounts.requestPasswordReset(user.getEmail()); assertEquals(1, jobs.count());
        jobs.deleteAll(); send(Purpose.VERIFY_EMAIL); String token = deliveredToken;
        accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), token)); assertTrue(users.findById(user.getId()).orElseThrow().isEmailVerified());
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), token)));
    }
    @Test void failedSmtpDeliveryKeepsRetryableJobAndDoesNotInventASentToken() {
        accounts.requestPasswordReset(user.getEmail());
        doThrow(new org.springframework.mail.MailAuthenticationException("fixture")).when(mail).send(anyString(), any(), anyString());
        Long id = jobs.findAll().getFirst().getId(); deliver(id);
        var job = jobs.findById(id).orElseThrow(); assertEquals(1, job.getAttempts()); assertFalse(job.isFailed()); assertTrue(job.getNextAttemptAt().isAfter(Instant.now()));
        assertNull(users.findById(user.getId()).orElseThrow().getPasswordResetHash());
    }
    @Test void mailRetriesStopAndAnExplicitNewRequestCanRetryAfterTheCooldown() {
        accounts.requestPasswordReset(user.getEmail());
        doThrow(new org.springframework.mail.MailAuthenticationException("fixture")).when(mail).send(anyString(), any(), anyString());
        Long id = jobs.findAll().getFirst().getId();
        for (int attempt = 0; attempt < 5; attempt++) {
            var job = jobs.findById(id).orElseThrow(); job.setNextAttemptAt(Instant.now().minusSeconds(1)); jobs.save(job); deliver(id);
        }
        assertTrue(jobs.findById(id).orElseThrow().isFailed()); deliver(id);
        verify(mail, times(5)).send(anyString(), any(), anyString());
        var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
        accounts.requestPasswordReset(user.getEmail()); var retry = jobs.findById(id).orElseThrow();
        assertFalse(retry.isFailed()); assertEquals(0, retry.getAttempts());
    }
    @Test void brokerFailureRollsBackPublishAndLeavesOutboxPendingWithoutSendingMail() {
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        doThrow(new IllegalStateException("broker fixture")).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        assertThrows(IllegalStateException.class, () -> publisher.publish(job.getId()));
        var saved = jobs.findById(job.getId()).orElseThrow();
        assertNull(saved.getDispatchedUntil()); assertEquals(0, saved.getAttempts());
        assertEquals(job.getRevision(), saved.getRevision()); verify(mail, never()).send(anyString(), any(), anyString());
        assertTrue(jobs.readyIds(Instant.now(), org.springframework.data.domain.PageRequest.of(0, 10)).contains(job.getId()));
    }
    @Test void publishWaitsForBrokerAndUsesLeaseWithoutPuttingTokensOrEmailsInRabbitMq() {
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        publisher.publish(job.getId()); publisher.publish(job.getId());
        var captured = org.mockito.ArgumentCaptor.forClass(Message.class);
        verify(rabbit, times(1)).send(eq(""), eq("luyenladau.account-mail.v1"), captured.capture(), any(CorrelationData.class));
        assertEquals(job.getId() + ":" + job.getRevision(), new String(captured.getValue().getBody(), StandardCharsets.UTF_8));
        assertEquals(MessageDeliveryMode.PERSISTENT, captured.getValue().getMessageProperties().getDeliveryMode());
        assertTrue(jobs.findById(job.getId()).orElseThrow().getDispatchedUntil().isAfter(Instant.now()));
        assertTrue(jobs.readyIds(Instant.now(), org.springframework.data.domain.PageRequest.of(0, 10)).isEmpty());
        verify(mail, never()).send(anyString(), any(), anyString());
    }
    @Test void brokerNackLeavesOutboxPending() {
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(false, "fixture nack"));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        assertThrows(IllegalStateException.class, () -> publisher.publish(job.getId()));
        assertNull(jobs.findById(job.getId()).orElseThrow().getDispatchedUntil());
        verify(mail, never()).send(anyString(), any(), anyString());
    }
    @Test void returnedMessageEvenWithBrokerAckLeavesOutboxPending() {
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(3);
            correlation.setReturned(new ReturnedMessage(call.getArgument(2), 312, "NO_ROUTE", "", "missing"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst();
        assertThrows(IllegalStateException.class, () -> publisher.publish(job.getId()));
        assertNull(jobs.findById(job.getId()).orElseThrow().getDispatchedUntil());
        verify(mail, never()).send(anyString(), any(), anyString());
    }
    @Test void expiredLeaseRepublishesAndDuplicateMessagesDoNotSendAgain() {
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst(); publisher.publish(job.getId());
        job = jobs.findById(job.getId()).orElseThrow(); job.setDispatchedUntil(Instant.now().minusSeconds(1)); jobs.save(job);
        publisher.publish(job.getId()); verify(rabbit, times(2)).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        delivery.deliver(job.getId(), job.getRevision()); delivery.deliver(job.getId(), job.getRevision());
        verify(mail, times(1)).send(anyString(), any(), anyString()); assertEquals(0, jobs.count());
    }
    @Test void staleMessageCannotSendANewlyRequeuedJob() {
        accounts.requestPasswordReset(user.getEmail()); var old = jobs.findAll().getFirst();
        var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
        accounts.requestPasswordReset(user.getEmail()); var fresh = jobs.findById(old.getId()).orElseThrow();
        assertNotEquals(old.getRevision(), fresh.getRevision());
        delivery.deliver(old.getId(), old.getRevision()); verify(mail, never()).send(anyString(), any(), anyString());
        delivery.deliver(fresh.getId(), fresh.getRevision()); verify(mail, times(1)).send(anyString(), any(), anyString());
    }
    @Test void concurrentPublishersOnlyPublishOneEventPerLease() throws Exception {
        accounts.requestPasswordReset(user.getEmail()); Long id = jobs.findAll().getFirst().getId();
        var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            var one = pool.submit(() -> { start.await(); publisher.publish(id); return 1; });
            var two = pool.submit(() -> { start.await(); publisher.publish(id); return 1; }); start.countDown();
            one.get(10, TimeUnit.SECONDS); two.get(10, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        verify(rabbit, times(1)).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }
    @Test void legacyJobsReceiveARevisionBeforePublishing() {
        accounts.requestPasswordReset(user.getEmail()); var job = jobs.findAll().getFirst(); job.setRevision(null); jobs.save(job);
        publisher.publish(job.getId()); var saved = jobs.findById(job.getId()).orElseThrow();
        assertNotNull(saved.getRevision()); delivery.deliver(saved.getId(), saved.getRevision()); assertEquals(0, jobs.count());
    }
    private void allowResend() {
        var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
    }
    @Test void fiveWrongOtpsCommitTheirAttemptsAndBlockResetAndResendForTenMinutes() {
        doReturn("012345").when(resetOtp).create(); send(Purpose.RESET_PASSWORD);
        for (int i = 1; i <= 5; i++) {
            expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "999999", "NewPassword123!")));
            assertEquals(i, users.findById(user.getId()).orElseThrow().getPasswordResetAttempts());
        }
        var blocked = users.findById(user.getId()).orElseThrow();
        assertNotNull(blocked.getPasswordResetBlockedUntil()); assertTrue(blocked.getPasswordResetBlockedUntil().isAfter(Instant.now().plusSeconds(590)));
        assertNull(blocked.getPasswordResetHash()); assertNull(blocked.getPasswordResetNonce());
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "012345", "NewPassword123!")));
        allowResend(); accounts.requestPasswordReset(user.getEmail()); assertEquals(0, jobs.count());
        blocked = users.findById(user.getId()).orElseThrow(); blocked.setPasswordResetBlockedUntil(Instant.now().minusSeconds(1)); users.save(blocked);
        send(Purpose.RESET_PASSWORD); assertEquals(0, users.findById(user.getId()).orElseThrow().getPasswordResetAttempts());
        accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), deliveredToken, "NewPassword123!"));
    }
    @Test void resendingInvalidatesTheOldOtpAndDoesNotResetTheGuessingCounter() {
        doReturn("012345", "654321").when(resetOtp).create(); send(Purpose.RESET_PASSWORD);
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "999999", "NewPassword123!")));
        allowResend(); accounts.requestPasswordReset(user.getEmail());
        assertNull(users.findById(user.getId()).orElseThrow().getPasswordResetHash());
        deliver(jobs.findAll().getFirst().getId()); assertEquals("654321", deliveredToken);
        assertEquals(1, users.findById(user.getId()).orElseThrow().getPasswordResetAttempts());
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "012345", "NewPassword123!")));
        accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "654321", "NewPassword123!"));
    }
    @Test void identicalCodesForDifferentUsersHaveDifferentStoredHashes() {
        doReturn("000007").when(resetOtp).create(); send(Purpose.RESET_PASSWORD);
        var first = users.findById(user.getId()).orElseThrow();
        var second = users.save(User.builder().email("second@example.test").username("second").password(encoder.encode("Password123!"))
                .role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        accounts.requestPasswordReset(second.getEmail()); deliver(jobs.findAll().getFirst().getId());
        var saved = users.findById(second.getId()).orElseThrow();
        assertNotEquals(first.getPasswordResetHash(), saved.getPasswordResetHash());
        assertFalse(resetOtp.matches(first.getId(), first.getPasswordResetNonce(), "000007", saved.getPasswordResetHash()));
    }
    @Test void unknownAndAmbiguousEmailsUseTheSameGenericOtpFailure() {
        send(Purpose.RESET_PASSWORD);
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword("missing@example.test", deliveredToken, "NewPassword123!")));
        users.save(User.builder().email("OWNER@example.test").username("ambiguous").password(encoder.encode("Password123!"))
                .role(Role.USER).authProvider(AuthProvider.LOCAL).build());
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), deliveredToken, "NewPassword123!")));
        assertEquals(0, users.findById(user.getId()).orElseThrow().getPasswordResetAttempts());
    }
    @Test void expiredOtpDoesNotChangePasswordOrCreateASession() {
        send(Purpose.RESET_PASSWORD); var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetExpiresAt(Instant.now().minusSeconds(1)); users.save(saved);
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), deliveredToken, "NewPassword123!")));
        assertEquals(0, tokens.count()); assertTrue(encoder.matches("Password123!", users.findById(user.getId()).orElseThrow().getPassword()));
    }
    @Test void aFreshRequestAfterOtpExpiryStartsANewAttemptWindow() {
        doReturn("012345", "654321").when(resetOtp).create(); send(Purpose.RESET_PASSWORD);
        expectCode(ErrorCode.INVALID_PASSWORD_RESET_OTP, () -> accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "999999", "NewPassword123!")));
        var saved = users.findById(user.getId()).orElseThrow(); saved.setPasswordResetExpiresAt(Instant.now().minusSeconds(1));
        saved.setPasswordResetRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
        send(Purpose.RESET_PASSWORD); assertEquals(0, users.findById(user.getId()).orElseThrow().getPasswordResetAttempts());
        accounts.resetPassword(new AccountRequests.ResetPassword(user.getEmail(), "654321", "NewPassword123!"));
    }
    @Test void concurrentWrongCodesCannotLoseAttemptCounts() throws Exception {
        doReturn("012345").when(resetOtp).create(); send(Purpose.RESET_PASSWORD);
        var pool = Executors.newFixedThreadPool(5); var start = new CountDownLatch(1);
        try {
            var requests = new java.util.ArrayList<Future<Integer>>();
            for (int i = 0; i < 5; i++) requests.add(pool.submit(() -> attemptReset(start, "999999", "NewPassword123!")));
            start.countDown(); for (var request : requests) assertEquals(0, request.get(10, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
        var saved = users.findById(user.getId()).orElseThrow(); assertEquals(5, saved.getPasswordResetAttempts()); assertNotNull(saved.getPasswordResetBlockedUntil());
    }
    @Test void fiveWrongVerificationOtpsPersistAndBlockEvenPublicResends() {
        doReturn("012345").when(resetOtp).create(); user.setRegistrationPending(true); users.save(user); send(Purpose.VERIFY_EMAIL);
        for (int attempt = 1; attempt <= 5; attempt++) {
            expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "999999")));
            assertEquals(attempt, users.findById(user.getId()).orElseThrow().getEmailVerificationAttempts());
        }
        var saved = users.findById(user.getId()).orElseThrow(); assertTrue(saved.isRegistrationPending()); assertFalse(saved.isEmailVerified());
        assertNull(saved.getEmailVerificationHash()); assertNotNull(saved.getEmailVerificationBlockedUntil());
        saved.setEmailVerificationRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
        accounts.requestVerificationCode(user.getEmail()); assertEquals(0, jobs.count());
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "012345")));
        saved = users.findById(user.getId()).orElseThrow(); saved.setEmailVerificationBlockedUntil(Instant.now().minusSeconds(1)); users.save(saved);
        send(Purpose.VERIFY_EMAIL); accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), deliveredToken));
        assertFalse(users.findById(user.getId()).orElseThrow().isRegistrationPending());
    }
    @Test void verificationResendInvalidatesOldCodeAndPreservesWrongAttempts() {
        doReturn("012345", "654321").when(resetOtp).create(); send(Purpose.VERIFY_EMAIL);
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "999999")));
        var saved = users.findById(user.getId()).orElseThrow(); saved.setEmailVerificationRequestedAt(Instant.now().minusSeconds(61)); users.save(saved);
        accounts.requestVerificationCode(user.getEmail()); accounts.requestVerificationCode(user.getEmail()); assertEquals(1, jobs.count());
        assertNull(users.findById(user.getId()).orElseThrow().getEmailVerificationHash()); deliver(jobs.findAll().getFirst().getId());
        assertEquals(1, users.findById(user.getId()).orElseThrow().getEmailVerificationAttempts());
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "012345")));
        accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "654321"));
    }
    @Test void expiredAndUnknownVerificationRequestsNeverVerifyAnAccount() {
        send(Purpose.VERIFY_EMAIL); var saved = users.findById(user.getId()).orElseThrow(); saved.setEmailVerificationExpiresAt(Instant.now().minusSeconds(1)); users.save(saved);
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), deliveredToken)));
        expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp("missing@example.test", deliveredToken)));
        accounts.requestVerificationCode("missing@example.test"); assertEquals(0, jobs.count());
        assertFalse(users.findById(user.getId()).orElseThrow().isEmailVerified());
    }
    @Test void verificationCodeIsConsumedOnlyOnceUnderConcurrentRequests() throws Exception {
        send(Purpose.VERIFY_EMAIL); String code = deliveredToken; var pool = Executors.newFixedThreadPool(2); var start = new CountDownLatch(1);
        try {
            Callable<Integer> action = () -> { start.await(); try { accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), code)); return 1; }
                catch (AppException error) { assertEquals(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, error.getErrorCode()); return 0; } };
            var one = pool.submit(action); var two = pool.submit(action); start.countDown();
            assertEquals(1, one.get(10, TimeUnit.SECONDS) + two.get(10, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
    @Test void verificationAndPasswordResetHashesAreSeparatedByPurpose() {
        String nonce = "fixture-nonce";
        String resetHash = resetOtp.hash(user.getId(), nonce, "012345");
        String verifyHash = resetOtp.hashForPurpose("VERIFY_EMAIL", user.getId(), nonce, "012345");
        assertNotEquals(resetHash, verifyHash);
        assertFalse(resetOtp.matches(user.getId(), nonce, "012345", verifyHash));
        assertFalse(resetOtp.matchesForPurpose("VERIFY_EMAIL", user.getId(), nonce, "012345", resetHash));
    }
    @Test void concurrentWrongVerificationCodesKeepAllFiveAttempts() throws Exception {
        doReturn("012345").when(resetOtp).create(); send(Purpose.VERIFY_EMAIL);
        var pool = Executors.newFixedThreadPool(5); var start = new CountDownLatch(1);
        try {
            var requests = new java.util.ArrayList<Future<Integer>>();
            for (int i = 0; i < 5; i++) requests.add(pool.submit(() -> {
                start.await(); expectCode(ErrorCode.INVALID_EMAIL_VERIFICATION_OTP, () -> accounts.verifyEmail(new AccountRequests.EmailOtp(user.getEmail(), "999999"))); return 0;
            }));
            start.countDown(); for (var request : requests) assertEquals(0, request.get(10, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
        var saved = users.findById(user.getId()).orElseThrow(); assertEquals(5, saved.getEmailVerificationAttempts()); assertNotNull(saved.getEmailVerificationBlockedUntil());
    }
    @Test void mailUnavailableDoesNotCreateAPendingRegistration() {
        doThrow(new AppException(ErrorCode.MAIL_UNAVAILABLE)).when(mail).requireReady();
        expectCode(ErrorCode.MAIL_UNAVAILABLE, () -> auth.register(RegisterRequest.builder().email("new@example.test").username("new_owner").password("Password123!").build()));
        assertEquals(1, users.count()); assertEquals(0, jobs.count()); assertEquals(0, tokens.count());
    }
    @Test void pendingRegistrationCannotReceiveSessionsEvenThroughRefresh() {
        user.setRegistrationPending(true); users.save(user);
        expectCode(ErrorCode.EMAIL_VERIFICATION_REQUIRED, () -> auth.issueSession(users.findById(user.getId()).orElseThrow()));
        var token = new com.luyenladau.domain.auth.entity.RefreshToken(); token.setUser(user); token.setToken("fixture-legacy-refresh"); token.setExpiryDate(Instant.now().plusSeconds(3600)); tokens.save(token);
        expectCode(ErrorCode.EMAIL_VERIFICATION_REQUIRED, () -> auth.refreshToken(RefreshTokenRequest.builder().refreshToken(token.getToken()).build()));
        assertEquals(1, tokens.count());
    }
}
