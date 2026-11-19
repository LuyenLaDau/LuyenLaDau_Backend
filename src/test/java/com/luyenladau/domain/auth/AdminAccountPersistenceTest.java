package com.luyenladau.domain.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.enums.*;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.*;
import com.luyenladau.common.dto.request.auth.*;
import com.luyenladau.domain.auth.entity.*;
import com.luyenladau.domain.auth.repository.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.admin.repository.AdminAuditRepository;
import com.luyenladau.domain.admin.service.*;
import com.luyenladau.domain.evaluation.entity.CvEvaluation;
import com.luyenladau.domain.evaluation.repository.CvEvaluationRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.security.crypto.password.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties={"spring.datasource.url=jdbc:h2:mem:admin_accounts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false", "jwt.secret=c3VwZXItc2VjcmV0LXRlc3Qta2V5LXdpdGgtYXQtbGVhc3QtMzItYnl0ZXM=", "jwt.access-token-expiration-ms=900000", "jwt.refresh-token-expiration-ms=604800000", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=AdminAccountPersistenceTest.Config.class)
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class AdminAccountPersistenceTest {
    @Configuration @EntityScan("com.luyenladau.domain") @EnableJpaRepositories("com.luyenladau.domain")
    @Import({AdminUserService.class, AdminAuditService.class, AdminConfirmationService.class, CurrentUserService.class, RefreshTokenService.class, AuthService.class, JwtService.class,
        com.luyenladau.domain.questionbank.service.QuestionBankService.class})
    static class Config {
        @Bean PasswordEncoder passwords() { return new BCryptPasswordEncoder(4); }
        @Bean ObjectMapper json() { return new ObjectMapper().findAndRegisterModules(); }
    }
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository tokens;
    @Autowired AccountEmailJobRepository jobs;
    @Autowired CvEvaluationRepository cvs;
    @Autowired AdminAuditRepository audit;
    @Autowired AdminUserService admin;
    @Autowired AuthService auth;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtService jwt;
    @Autowired com.luyenladau.domain.questionbank.service.QuestionBankService questionService;
    @Autowired com.luyenladau.domain.questionbank.repository.QuestionBankRepository questions;
    @MockBean GoogleOAuth2Service google;
    @MockBean AccountMailService mail;
    User first, second, candidate;
    @BeforeEach void setup() {
        audit.deleteAll(); questions.deleteAll(); cvs.deleteAll(); jobs.deleteAll(); tokens.deleteAll(); users.deleteAll();
        first = user("first", Role.ADMIN); second = user("second", Role.ADMIN); candidate = user("candidate", Role.USER);
        as(first);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private User user(String name, Role role) { return users.save(User.builder().username(name).email(name+"@example.test").role(role).password(passwords.encode("AdminPassword123!")).build()); }
    private void as(User user) { SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), "", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))); }

    @Test void listsAndPaginatesAccountsWithoutOptionalFilters() {
        for (String keyword : new String[]{null, "", "   "}) {
            var page = admin.getUsers(keyword, null, null, 0, 2);
            assertEquals(3, page.getTotalElements()); assertEquals(2, page.getTotalPages());
            assertEquals(List.of(candidate.getId(), second.getId()), page.getContent().stream().map(row -> row.getId()).toList());
        }
        var next = admin.getUsers(null, "", null, 1, 2);
        assertEquals(3, next.getTotalElements());
        assertEquals(List.of(first.getId()), next.getContent().stream().map(row -> row.getId()).toList());
        assertTrue(admin.getUsers(null, null, null, 2, 2).isEmpty());
    }

    @Test void searchesUsernamesAndEmailsIgnoringCaseAndOuterWhitespace() {
        for (String keyword : new String[]{" cAnDiDaTe ", " CANDIDATE@EXAMPLE.TEST ", "DIDAT"}) {
            var page = admin.getUsers(keyword, null, null, 0, 12);
            assertEquals(1, page.getTotalElements()); assertEquals(candidate.getId(), page.getContent().getFirst().getId());
        }
        assertEquals(3, admin.getUsers("@EXAMPLE.TEST", null, null, 0, 12).getTotalElements());
        assertTrue(admin.getUsers("no_matching_account", null, null, 0, 12).isEmpty());
    }

    @Test void combinesOptionalKeywordRoleAndEnabledFiltersWithoutNullTypeErrors() {
        candidate.setEnabled(false); users.save(candidate);
        assertEquals(2, admin.getUsers(null, "admin", null, 0, 12).getTotalElements());
        assertEquals(2, admin.getUsers(null, null, true, 0, 12).getTotalElements());
        var disabled = admin.getUsers(null, "USER", false, 0, 12);
        assertEquals(1, disabled.getTotalElements()); assertEquals(candidate.getId(), disabled.getContent().getFirst().getId());
        assertFalse(disabled.getContent().getFirst().isEnabled());
        assertEquals(1, admin.getUsers(" CANDIDATE ", "USER", false, 0, 12).getTotalElements());
        assertTrue(admin.getUsers("candidate", "ADMIN", null, 0, 12).isEmpty());
        assertTrue(admin.getUsers(null, "USER", true, 0, 12).isEmpty());
    }

    @Test void suspensionRevokesJwtRefreshAndRecoveryWithoutDeletingHistoryAndReactivationDoesNotReviveOldTokens() {
        var session = auth.login(LoginRequest.builder().identifier(candidate.getEmail()).password("AdminPassword123!").build());
        var saved = cvs.save(CvEvaluation.builder().userId(candidate.getId()).fileName("cv.pdf").fileContent(new byte[]{1,2,3}).build());
        admin.setEnabled(candidate.getId(), false, "Abusive activity", first.getEmail(), "AdminPassword123!", null);
        var disabled = users.findById(candidate.getId()).orElseThrow();
        assertFalse(disabled.isEnabled()); assertEquals("Abusive activity", disabled.getDisabledReason());
        assertFalse(jwt.isTokenValid(session.getAccessToken(), new AccountPrincipal(disabled)));
        assertTrue(tokens.findAll().stream().noneMatch(token -> session.getRefreshToken().equals(token.getToken())));
        assertTrue(cvs.findByIdAndUserId(saved.getId(), candidate.getId()).isPresent());
        assertThrows(AppException.class, () -> auth.login(LoginRequest.builder().identifier(candidate.getEmail()).password("AdminPassword123!").build()));
        admin.setEnabled(candidate.getId(), true, null, first.getEmail(), "AdminPassword123!", null);
        var active = users.findById(candidate.getId()).orElseThrow();
        assertFalse(jwt.isTokenValid(session.getAccessToken(), new AccountPrincipal(active)));
        assertNotNull(auth.login(LoginRequest.builder().identifier(candidate.getEmail()).password("AdminPassword123!").build()).getAccessToken());
        assertEquals(2, audit.count());
        assertTrue(audit.findAll().stream().noneMatch(event -> event.getAfterState().contains("AdminPassword")));
    }
    @Test void selfMutationAndUnconfirmedRoleChangesAreRejectedWithoutAuditOrMutation() {
        assertThrows(AppException.class, () -> admin.updateUserRole(first.getId(), "USER", first.getEmail(), "AdminPassword123!", null));
        assertThrows(AppException.class, () -> admin.setEnabled(first.getId(), false, "reason", first.getEmail(), "AdminPassword123!", null));
        assertThrows(AppException.class, () -> admin.updateUserRole(candidate.getId(), "ADMIN", first.getEmail(), null, null));
        assertEquals(Role.USER, users.findById(candidate.getId()).orElseThrow().getRole()); assertEquals(0, audit.count());
        assertThrows(AppException.class, () -> admin.getUsers("", "unknown", -1, 100000));
    }
    @Test void concurrentCrossDemotionsKeepAnActiveAdministratorAndRecheckTheActorAfterLocking() throws Exception {
        var executor = Executors.newFixedThreadPool(2); var start = new CyclicBarrier(2);
        try {
            java.util.function.BiFunction<User, User, Callable<Boolean>> operation = (actor, target) -> () -> {
                as(actor); start.await(5, TimeUnit.SECONDS);
                try { admin.updateUserRole(target.getId(), "USER", actor.getEmail(), "AdminPassword123!", null); return true; }
                catch (AppException denied) { return false; }
                finally { SecurityContextHolder.clearContext(); }
            };
            var a = executor.submit(operation.apply(first, second)); var b = executor.submit(operation.apply(second, first));
            int succeeded = (a.get(15, TimeUnit.SECONDS) ? 1 : 0) + (b.get(15, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, succeeded); assertEquals(1, users.countByRoleAndEnabled(Role.ADMIN, true)); assertEquals(1, audit.count());
        } finally { executor.shutdownNow(); }
    }

    @Test void draftPublicationArchiveAndRestoreRespectVisibilityVersionsAndDuplicateProtection() {
        var request = com.luyenladau.common.dto.request.questionbank.CreateQuestionBankRequest.builder()
                .category("Backend").level("JUNIOR").question("What is a transaction?").answer("An atomic unit of work.").build();
        var draft = questionService.createQuestion(request);
        assertEquals("DRAFT", draft.getStatus());
        assertThrows(AppException.class, () -> questionService.getQuestionById(draft.getId()));
        assertThrows(AppException.class, () -> questionService.createQuestion(request));
        var published = questionService.setStatus(draft.getId(), ContentStatus.PUBLISHED, draft.getVersion());
        assertEquals("PUBLISHED", questionService.getQuestionById(draft.getId()).getStatus());
        assertTrue(published.getVersion() > draft.getVersion());
        var stale = assertThrows(AppException.class, () -> questionService.setStatus(draft.getId(), ContentStatus.ARCHIVED, draft.getVersion()));
        assertEquals(ErrorCode.STALE_CONTENT, stale.getErrorCode());
        questionService.deleteQuestion(draft.getId());
        var archived = questions.findById(draft.getId()).orElseThrow();
        assertEquals(ContentStatus.ARCHIVED, archived.getStatus());
        assertThrows(AppException.class, () -> questionService.getQuestionById(draft.getId()));
        var restored = questionService.setStatus(draft.getId(), ContentStatus.DRAFT, archived.getVersion());
        assertEquals("DRAFT", restored.getStatus()); assertEquals(1, questions.count()); assertEquals(4, audit.count());
    }
}
