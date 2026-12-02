package com.luyenladau.domain.trial.service;

import com.luyenladau.config.RedisRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrialGuestServiceTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void onlyTestModeAllowsAnExplicitFreshAttempt(boolean enabled) {
        var service = new TrialGuestService(mock(JdbcTemplate.class), mock(RedisRateLimiter.class));
        ReflectionTestUtils.setField(service, "secret", "local-test-signing-secret");
        ReflectionTestUtils.setField(service, "testMode", enabled);
        String token = service.issue("127.0.0.1");
        var controller = new com.luyenladau.domain.trial.controller.TrialController(service, null, null);
        ReflectionTestUtils.setField(controller, "allowedOrigins", "http://localhost:5173");
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("Origin", "http://localhost:5173");
        request.setCookies(new jakarta.servlet.http.Cookie(TrialGuestService.COOKIE_NAME, token));
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        controller.bootstrap(request, response, true);
        var renewed = response.getCookie(TrialGuestService.COOKIE_NAME);
        assertNotNull(renewed);
        assertEquals(!enabled, token.equals(renewed.getValue()));
        assertNotNull(service.requireGuest(renewed.getValue()));
        var reload = new org.springframework.mock.web.MockHttpServletResponse();
        controller.bootstrap(request, reload, false);
        assertEquals(token, reload.getCookie(TrialGuestService.COOKIE_NAME).getValue());
    }
    @Test void normalModeStillEnforcesQuotas() {
        var limits = mock(RedisRateLimiter.class);
        var service = new TrialGuestService(mock(JdbcTemplate.class), limits);
        when(limits.check(anyString(), anyString(), anyInt(), any())).thenReturn(1L);
        assertThrows(com.luyenladau.common.exception.AppException.class, () -> service.admitCv("127.0.0.1"));
        assertThrows(com.luyenladau.common.exception.AppException.class, () -> service.issue("127.0.0.1"));
    }
    @Test void testModeBypassesQuotasButStillValidatesGuestTokens() {
        var limits = mock(RedisRateLimiter.class);
        var service = new TrialGuestService(mock(JdbcTemplate.class), limits);
        ReflectionTestUtils.setField(service, "secret", "local-test-signing-secret");
        ReflectionTestUtils.setField(service, "testMode", true);
        String token = service.issue("127.0.0.1");
        assertNotNull(service.requireGuest(token));
        assertThrows(RuntimeException.class, () -> service.requireGuest("invalid"));
        service.admitCv("127.0.0.1");
        service.admitInterview("127.0.0.1");
        service.admitInterviewTurn("127.0.0.1");
        service.admitParse(service.requireGuest(token), "127.0.0.1");
        service.admitStorage(service.requireGuest(token), "127.0.0.1");
        verifyNoInteractions(limits);
    }
}
