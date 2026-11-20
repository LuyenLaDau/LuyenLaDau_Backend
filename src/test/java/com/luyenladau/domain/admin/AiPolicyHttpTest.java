package com.luyenladau.domain.admin;

import com.luyenladau.config.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.controller.AiPolicyController;
import com.luyenladau.domain.admin.service.AiPolicyService;
import com.luyenladau.integration.ai.client.InternalAiPolicyController;
import com.luyenladau.domain.auth.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value={AiPolicyController.class, InternalAiPolicyController.class, AiPolicyHttpTest.Probe.class}, properties={"ai.service.api-key=fixture-service-secret-at-least-32-chars", "logging.level.root=WARN", "debug=false"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, AiPolicyConfiguration.class, AiPolicyHttpTest.Probe.class})
class AiPolicyHttpTest {
    @Autowired MockMvc mvc;
    @MockBean AiPolicyService policy;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;
    @MockBean RedisRateLimiter limiter;
    @RestController static class Probe {
        @RequestMapping({"/interviews/start", "/api/interviews/start", "/interviews/42/turns/stream", "/api/interviews/42/transcriptions", "/evaluations/cv/rate", "/interviews/42/finish", "/interviews/ai-access", "/api/interviews/42/ai-access", "/interviews/history", "/api/evaluations/cv/history", "/interviews/42/abandon", "/interviews/42/turns/1/cancel", "/api/problems/1/run"})
        String hit() { return "handler-reached"; }
    }
    @ParameterizedTest @ValueSource(strings={"/interviews/start","/api/interviews/start","/interviews/42/turns/stream","/api/interviews/42/transcriptions","/evaluations/cv/rate","/interviews/42/finish"})
    @WithMockUser void blocksNewAiWorkBeforeControllerInvocation(String path) throws Exception {
        doThrow(new AppException(ErrorCode.USER_AI_DISABLED)).when(policy).requireCurrentAccess();
        mvc.perform(post(path)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(1217));
    }
    @ParameterizedTest @ValueSource(strings={"/interviews/ai-access", "/api/interviews/42/ai-access"})
    @WithMockUser void oldLoginCannotAcquireAnotherMediaTicketWhileDisabled(String path) throws Exception {
        doThrow(new AppException(ErrorCode.AI_SYSTEM_DISABLED)).when(policy).requireCurrentAccess();
        mvc.perform(get(path)).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value(1216));
    }
    @Test @WithMockUser void historyAbandonCancelAndCodeRemainAccessible() throws Exception {
        mvc.perform(get("/interviews/history")).andExpect(status().isOk());
        mvc.perform(get("/api/evaluations/cv/history")).andExpect(status().isOk());
        mvc.perform(post("/interviews/42/abandon")).andExpect(status().isOk());
        mvc.perform(post("/interviews/42/turns/1/cancel")).andExpect(status().isOk());
        mvc.perform(post("/api/problems/1/run")).andExpect(status().isOk());
        verify(policy, never()).requireCurrentAccess();
    }
    @Test @WithMockUser void normalUserCannotReadOrChangeAdminControls() throws Exception {
        mvc.perform(get("/admin/ai/access")).andExpect(status().isForbidden());
        mvc.perform(put("/admin/ai/access").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isForbidden());
        mvc.perform(put("/admin/users/20/ai-access").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}")).andExpect(status().isForbidden());
        verifyNoInteractions(policy);
    }
    @Test @WithMockUser(roles="ADMIN") void adminControlDoesNotRequireAiServiceToBeAvailable() throws Exception {
        when(policy.setSystemEnabled(false,"password",null)).thenReturn(new AiPolicyService.SystemAccess(false));
        mvc.perform(put("/admin/ai/access").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false,\"currentPassword\":\"password\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.enabled").value(false));
        mvc.perform(put("/admin/users/20/ai-access").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false,\"currentPassword\":\"password\"}"))
                .andExpect(status().isOk());
        verify(policy).setUserEnabled(20L,false,"password",null);
    }
    @Test void internalMediaCheckRequiresServiceSecretAndNeverExposesUserData() throws Exception {
        mvc.perform(get("/internal/ai-access/20")).andExpect(status().isUnauthorized());
        verifyNoInteractions(policy);
        when(policy.access(20L)).thenReturn(new AiPolicyService.Access(false,true,false,"disabled"));
        mvc.perform(get("/internal/ai-access/20").header("X-Internal-API-Key","fixture-service-secret-at-least-32-chars"))
                .andExpect(status().isOk()).andExpect(content().json("{\"allowed\":false}"));
    }
    @Test void bothAliasesClassifyAllGenerationEndpointsWithoutBlockingReads() {
        for (String prefix : new String[]{"", "/api"}) {
            for (String path : new String[]{"/interviews/start","/interviews/parse-cv","/interviews/42/retry","/interviews/42/turns","/interviews/42/turns/stream","/interviews/42/finish","/interviews/42/transcriptions","/evaluations/scenario-a","/evaluations/scenario-b","/evaluations/cv/rate"})
                Assertions.assertTrue(AiPolicyConfiguration.requiresAi("POST",prefix+path),path);
            Assertions.assertFalse(AiPolicyConfiguration.requiresAi("GET",prefix+"/evaluations/cv/history"));
            Assertions.assertTrue(AiPolicyConfiguration.requiresAi("GET",prefix+"/evaluations/cv/presign-upload"));
        }
    }
}
