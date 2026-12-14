package com.luyenladau.domain.auth;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.controller.AccountController;
import com.luyenladau.domain.auth.controller.AuthController;
import com.luyenladau.domain.auth.controller.SessionResponseFactory;
import com.luyenladau.domain.auth.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockCookie;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest(value={AccountController.class, AuthController.class}, properties={"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, SessionResponseFactory.class})
class AccountHttpSecurityTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;

    @Autowired MockMvc mvc;
    @MockBean AccountService accounts;
    @MockBean AuthService auth;
    @MockBean CurrentUserService current;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService details;
    @Test void loginIssuesHttpOnlyCookiesWithoutReturningTokensInJson() throws Exception {
        when(auth.login(any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .accessToken("access-token").refreshToken("refresh-token").userId(1L).build());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"owner@example.test\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/")))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertTrue(
                        result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                                .anyMatch(value -> value.contains("Path=/auth") && !value.contains("Max-Age=0"))))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertTrue(
                        result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                                .anyMatch(value -> value.startsWith("lld_access_token=access-token;") && value.contains("HttpOnly") && value.contains("Path=/"))))
                .andExpect(jsonPath("$.result.accessToken").doesNotExist())
                .andExpect(jsonPath("$.result.refreshToken").doesNotExist());
    }
    @Test void refreshRequiresAllowedOriginAndReadsCookie() throws Exception {
        when(auth.refreshToken(any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .accessToken("next-access").refreshToken("next-refresh").userId(1L).build());
        mvc.perform(post("/auth/refresh").cookie(new MockCookie("lld_refresh_token", "old-refresh")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .cookie(new MockCookie("lld_refresh_token", "old-refresh")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertTrue(
                        result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                                .anyMatch(value -> value.contains("Path=/auth") && !value.contains("Max-Age=0"))))
                .andExpect(jsonPath("$.result.accessToken").doesNotExist())
                .andExpect(jsonPath("$.result.refreshToken").doesNotExist());
        verify(auth).refreshToken(argThat(request -> "old-refresh".equals(request.getRefreshToken())));
    }
    @Test void firstGooglePasswordSetupReplacesSessionCookiesAndKeepsAccountAndRefreshAccessible() throws Exception {
        var user = org.springframework.security.core.userdetails.User.withUsername("owner@example.test")
                .password("unused").roles("USER").build();
        for (String token : new String[]{"google-access", "renewed-access"}) {
            when(jwt.validateToken(token)).thenReturn(true);
            when(jwt.extractUsername(token)).thenReturn("owner@example.test");
            when(jwt.isTokenValid(token, user)).thenReturn(true);
        }
        when(details.loadUserByUsername("owner@example.test")).thenReturn(user);
        when(current.requireId()).thenReturn(42L);
        when(accounts.changePassword(eq(42L), any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .userId(42L).hasPassword(true).googleLinked(true).authProvider("BOTH")
                .accessToken("renewed-access").refreshToken("renewed-refresh").build());
        var response = mvc.perform(post("/account/password").secure(true)
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .cookie(new MockCookie("lld_access_token", "google-access"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"NewPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.result.hasPassword").value(true))
                .andExpect(jsonPath("$.result.googleLinked").value(true))
                .andExpect(jsonPath("$.result.authProvider").value("BOTH"))
                .andExpect(jsonPath("$.result.accessToken").doesNotExist())
                .andExpect(jsonPath("$.result.refreshToken").doesNotExist())
                .andReturn().getResponse();
        var access = response.getCookie("lld_access_token");
        org.junit.jupiter.api.Assertions.assertNotNull(access);
        org.junit.jupiter.api.Assertions.assertEquals("renewed-access", access.getValue());
        org.junit.jupiter.api.Assertions.assertTrue(access.isHttpOnly());
        org.junit.jupiter.api.Assertions.assertTrue(access.getSecure());
        org.junit.jupiter.api.Assertions.assertEquals("/", access.getPath());
        org.junit.jupiter.api.Assertions.assertEquals("Strict", access.getAttribute("SameSite"));
        // The root-path refresh cookie is cleared before the scoped cookie is set.
        var refresh = java.util.Arrays.stream(response.getCookies())
                .filter(cookie -> "lld_refresh_token".equals(cookie.getName()) && "/auth".equals(cookie.getPath()))
                .findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("renewed-refresh", refresh.getValue());
        org.junit.jupiter.api.Assertions.assertTrue(refresh.isHttpOnly());
        org.junit.jupiter.api.Assertions.assertTrue(refresh.getSecure());
        org.junit.jupiter.api.Assertions.assertTrue(refresh.getMaxAge() > 0);
        mvc.perform(get("/account").cookie(access)).andExpect(status().isOk());
        when(auth.refreshToken(any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .userId(42L).accessToken("next-access").refreshToken("next-refresh").build());
        mvc.perform(post("/auth/refresh").header(HttpHeaders.ORIGIN, "http://localhost:5173").cookie(refresh))
                .andExpect(status().isOk());
        verify(auth).refreshToken(argThat(request -> "renewed-refresh".equals(request.getRefreshToken())));
    }
    @Test void cookieAuthenticatedWritesRequireAllowedOrigin() throws Exception {
        mvc.perform(post("/account/profile").cookie(new MockCookie("lld_access_token", "access-token"))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/account/profile").header(HttpHeaders.ORIGIN, "https://untrusted.example")
                .cookie(new MockCookie("lld_access_token", "access-token"))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
    @Test void validAccessCookieAuthenticatesRequests() throws Exception {
        var user = org.springframework.security.core.userdetails.User.withUsername("owner@example.test")
                .password("unused").roles("USER").build();
        when(jwt.validateToken("access-token")).thenReturn(true);
        when(jwt.extractUsername("access-token")).thenReturn("owner@example.test");
        when(details.loadUserByUsername("owner@example.test")).thenReturn(user);
        when(jwt.isTokenValid("access-token", user)).thenReturn(true);
        when(current.requireId()).thenReturn(42L);
        mvc.perform(get("/account").cookie(new MockCookie("lld_access_token", "access-token")))
                .andExpect(status().isOk());
        mvc.perform(post("/account/password/setup").header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .cookie(new MockCookie("lld_access_token", "access-token")))
                .andExpect(status().isOk());
        verify(accounts).requestPasswordSetup(42L);
    }
    @Test void loginAcceptsIdentifierAndLegacyEmailOrUsernamePayloads() throws Exception {
        when(auth.login(any())).thenAnswer(ignored -> com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .accessToken("access-token").refreshToken("refresh-token").userId(1L).build());
        for (String field : new String[]{"identifier", "email", "username"}) {
            mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"" + field + "\":\"owner\",\"password\":\"Password123!\"}"))
                    .andExpect(status().isOk());
        }
        verify(auth, times(3)).login(argThat(request -> "owner".equals(request.getIdentifier())));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\" \",\"password\":\"Password123!\"}"))
                .andExpect(status().isBadRequest());
    }
    @Test void pendingUsernameLoginReturnsAnEmailChallengeWithoutTokens() throws Exception {
        when(auth.login(any())).thenThrow(new com.luyenladau.common.exception.EmailVerificationRequiredException("owner@example.test"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"owner\",\"password\":\"Password123!\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(1024))
                .andExpect(jsonPath("$.result.email").value("owner@example.test"))
                .andExpect(jsonPath("$.result.accessToken").doesNotExist());
    }
    @Test void databaseUsernameCollisionReturnsTheSameConflictAsThePreflightCheck() throws Exception {
        var violation = new org.hibernate.exception.ConstraintViolationException("Duplicate username",
                new java.sql.SQLException("Duplicate username", "23505"), "uq_users_username_ci");
        when(auth.register(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("Duplicate username", violation));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"owner\",\"email\":\"new@example.test\",\"password\":\"Password123!\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1010));
    }
    @Test void accountMutationsAndProfileRequireAuthentication() throws Exception {
        mvc.perform(get("/account")).andExpect(status().isUnauthorized());
        for (String route : new String[]{"/account/password", "/account/google", "/account/password/setup", "/account/email/verification", "/account/logout-all"})
            mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts);
    }
    @Test void recoveryEndpointsArePublicAndRejectWeakPasswordsBeforeCallingService() throws Exception {
        mvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"person@example.test\"}")).andExpect(status().isOk());
        mvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"owner@example.test\",\"otp\":\"012345\",\"newPassword\":\"weak\"}")).andExpect(status().isBadRequest());
        verify(accounts, never()).resetPassword(any());
        mvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"owner@example.test\",\"otp\":\"012345\"}")).andExpect(status().isOk());
        verify(accounts).verifyEmail(new com.luyenladau.common.dto.request.auth.AccountRequests.EmailOtp("owner@example.test", "012345"));
    }
    @Test @WithMockUser(username="owner@example.test")
    void ownershipComesFromAuthenticatedUserAndBodyCannotChooseAnotherUser() throws Exception {
        when(current.requireId()).thenReturn(42L);
        when(accounts.changePassword(eq(42L), any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .userId(42L).accessToken("renewed-access").refreshToken("renewed-refresh").build());
        mvc.perform(post("/account/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":99,\"currentPassword\":\"OldPassword1!\",\"newPassword\":\"NewPassword2!\"}")).andExpect(status().isOk());
        verify(accounts).changePassword(eq(42L), any());
    }
    @Test @WithMockUser(username="owner@example.test")
    void logoutAllOnlyRevokesTheAuthenticatedAccountEvenWhenTheBodySuppliesAnotherUser() throws Exception {
        when(current.requireId()).thenReturn(42L);
        mvc.perform(post("/account/logout-all").contentType(MediaType.APPLICATION_JSON).content("{\"userId\":99}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Đã đăng xuất tất cả các phiên."));
        verify(accounts).logoutAll(42L);
        verify(accounts, never()).logoutAll(99L);
    }
    @Test void rejectedRequestsReturnRetryAfterAndNeverReachAccountService() throws Exception {
        when(rateLimiter.check(eq("mail"), anyString(), eq(10), any())).thenReturn(1201L);
        mvc.perform(post("/auth/forgot-password").header("X-Forwarded-For", "spoofed")
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"owner@example.test\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "2"))
                .andExpect(jsonPath("$.code").value(1020));
        verify(rateLimiter).check(eq("mail"), eq("127.0.0.1"), eq(10), any());
        verifyNoInteractions(accounts);
    }
    @Test void unavailableRedisReturns503InsteadOfBypassingTheLimit() throws Exception {
        when(rateLimiter.check(anyString(), anyString(), anyInt(), any())).thenThrow(
                new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.RATE_LIMIT_UNAVAILABLE));
        mvc.perform(post("/auth/forgot-password").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"owner@example.test\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.code").value(1022));
        verifyNoInteractions(accounts);
    }
    @Test void resetAcceptsSixDigitOtpAndEmailAndRejectsLegacyLinksAndMalformedCodes() throws Exception {
        for (String otp : new String[]{"12345", "1234567", "12x456", ""}) {
            mvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(
                    "{\"email\":\"owner@example.test\",\"otp\":\"" + otp + "\",\"newPassword\":\"NewPassword123!\"}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(
                "{\"token\":\"" + "t".repeat(43) + "\",\"newPassword\":\"NewPassword123!\"}"))
                .andExpect(status().isBadRequest());
        verify(accounts, never()).resetPassword(any());
        mvc.perform(post("/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(
                "{\"email\":\"owner@example.test\",\"otp\":\"012345\",\"newPassword\":\"NewPassword123!\"}"))
                .andExpect(status().isOk());
        verify(accounts).resetPassword(new com.luyenladau.common.dto.request.auth.AccountRequests.ResetPassword("owner@example.test", "012345", "NewPassword123!"));
    }
    @Test void registrationReturnsAnEmailChallengeWithoutAnySessionTokens() throws Exception {
        when(auth.register(any())).thenReturn(new com.luyenladau.common.dto.resposne.auth.RegistrationResponse("new@example.test", true));
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                "{\"email\":\"new@example.test\",\"username\":\"new_owner\",\"password\":\"Password123!\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.result.verificationRequired").value(true))
                .andExpect(jsonPath("$.result.accessToken").doesNotExist()).andExpect(jsonPath("$.result.refreshToken").doesNotExist());
    }
    @Test void verificationResendIsPublicAndSharesTheMailRateLimit() throws Exception {
        mvc.perform(post("/auth/verification-code").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"pending@example.test\"}"))
                .andExpect(status().isOk());
        verify(accounts).requestVerificationCode("pending@example.test"); verify(rateLimiter).check(eq("mail"), anyString(), eq(10), any());
    }
    @Test void verificationRejectsMalformedOtpsAndLegacyTokenPayloadsBeforeCallingService() throws Exception {
        for (String body : new String[]{"{\"token\":\"" + "t".repeat(43) + "\"}", "{\"email\":\"owner@example.test\",\"otp\":\"12345\"}"})
            mvc.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        verify(accounts, never()).verifyEmail(any());
    }
    @Test @WithMockUser(username="owner@example.test")
    void authenticatedPasswordSetupAcceptsOnlyANewStrongPasswordAndTakesOwnerFromTheSession() throws Exception {
        when(current.requireId()).thenReturn(42L);
        when(accounts.changePassword(eq(42L), any())).thenReturn(com.luyenladau.common.dto.resposne.auth.AuthResponse.builder()
                .userId(42L).accessToken("renewed-access").refreshToken("renewed-refresh").build());
        mvc.perform(post("/account/password").contentType(MediaType.APPLICATION_JSON).content(
                "{\"userId\":99,\"newPassword\":\"weak\"}")).andExpect(status().isBadRequest());
        verify(accounts, never()).changePassword(anyLong(), any());
        mvc.perform(post("/account/password").contentType(MediaType.APPLICATION_JSON).content(
                "{\"userId\":99,\"newPassword\":\"NewPassword123!\"}")).andExpect(status().isOk());
        verify(accounts).changePassword(42L, new com.luyenladau.common.dto.request.auth.AccountRequests.ChangePassword(null, "NewPassword123!"));
    }
}
