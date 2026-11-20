package com.luyenladau.domain.admin;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.controller.AdminUserController;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.admin.controller.AdminOperationsController;
import com.luyenladau.domain.admin.controller.AdminAiController;
import com.luyenladau.domain.admin.controller.AdminAnalyticsController;
import com.luyenladau.domain.admin.service.*;
import com.luyenladau.domain.admin.repository.AdminAuditRepository;
import com.luyenladau.domain.auth.repository.AccountEmailJobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value={AdminUserController.class, AdminOperationsController.class, AdminAiController.class, AdminAnalyticsController.class}, properties={"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class AdminAccessControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AdminUserService users;
    @MockBean AdminOperationsService operations;
    @MockBean AdminServicesService services;
    @MockBean AdminAiService ai;
    @MockBean AdminAnalyticsService analytics;
    @MockBean AdminAuditRepository audit;
    @MockBean AccountEmailJobRepository jobs;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService details;
    @MockBean RedisRateLimiter rateLimiter;

    @Test void anonymousCannotReadAdministrationData() throws Exception {
        mvc.perform(get("/admin/overview")).andExpect(status().isUnauthorized());
        verifyNoInteractions(operations);
    }
    @ParameterizedTest @ValueSource(strings={"/admin/users", "/admin/users/statistics", "/admin/overview", "/admin/services", "/admin/audit", "/admin/mail-jobs", "/admin/ai", "/admin/ai/knowledge", "/admin/analytics"})
    @WithMockUser(roles="USER") void regularUserCannotReadAnyAdministrationData(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isForbidden());
        verifyNoInteractions(users, operations, services, audit, jobs, ai, analytics);
    }
    @Test @WithMockUser(roles="USER") void regularUserCannotSuspendOrRetryMail() throws Exception {
        mvc.perform(put("/admin/users/2/status").contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false,\"reason\":\"test\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/mail-jobs/7/retry").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(users, operations);
    }
    @Test @WithMockUser(roles="ADMIN") void legacyDeleteCannotRemoveAccounts() throws Exception {
        mvc.perform(delete("/admin/users/2")).andExpect(status().isBadRequest());
        verifyNoInteractions(users);
    }
    @Test @WithMockUser(roles="ADMIN") void missingEnabledFlagIsRejectedBeforeMutation() throws Exception {
        mvc.perform(put("/admin/users/2/status").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(users);
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN", "USER"})
    @WithMockUser(roles="ADMIN") void roleChangesAreRetiredEvenWithAnAdministratorSession(String requestedRole) throws Exception {
        mvc.perform(put("/admin/users/2/role").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + requestedRole + "\",\"currentPassword\":\"KnownPassword123!\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(1214));
        verifyNoInteractions(users);
    }

    @Test void anonymousCannotAccessAiOrKnowledge() throws Exception {
        mvc.perform(get("/admin/ai")).andExpect(status().isUnauthorized());
        mvc.perform(post("/admin/ai/knowledge").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"test\",\"metadata\":{}}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ai);
    }

    @Test @WithMockUser(roles="USER") void regularUserCannotMutateKnowledgeOrRunInference() throws Exception {
        mvc.perform(post("/admin/ai/test").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"test\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/ai/knowledge").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"test\",\"metadata\":{}}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/admin/ai/knowledge/1").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"test\",\"metadata\":{},\"version\":\"" + "a".repeat(64) + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/admin/ai/knowledge/1").param("version", "a".repeat(64))).andExpect(status().isForbidden());
        verifyNoInteractions(ai);
    }

    @Test @WithMockUser(roles="ADMIN") void invalidAiRequestsAreRejectedBeforeCallingUpstream() throws Exception {
        mvc.perform(post("/admin/ai/test").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/admin/ai/knowledge").param("size", "49")).andExpect(status().isBadRequest());
        mvc.perform(put("/admin/ai/knowledge/1").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"test\",\"metadata\":{}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/admin/ai/knowledge/1").param("version", "invalid")).andExpect(status().isBadRequest());
        verifyNoInteractions(ai);
    }

    @Test @WithMockUser(roles="ADMIN") void administratorCanCreateAndReadKnowledge() throws Exception {
        when(ai.createDocument("test", java.util.Map.of())).thenReturn(new AdminAiService.KnowledgeDocument(1, "test", java.util.Map.of(), "a".repeat(64)));
        mvc.perform(post("/admin/ai/knowledge").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"test\",\"metadata\":{}}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.result.id").value(1));
        mvc.perform(get("/admin/ai/knowledge")).andExpect(status().isOk());
        verify(ai).knowledge(0, 12, "");
    }

    @Test void analyticsRequiresAuthentication() throws Exception {
        mvc.perform(get("/admin/analytics")).andExpect(status().isUnauthorized()); verifyNoInteractions(analytics);
    }
    @Test @WithMockUser(roles="ADMIN") void administratorCanChooseTheAnalyticsRange() throws Exception {
        mvc.perform(get("/admin/analytics").param("days", "7")).andExpect(status().isOk());
        verify(analytics).analytics(7);
        mvc.perform(get("/admin/analytics")).andExpect(status().isOk()); verify(analytics).analytics(30);
        when(analytics.analytics(14)).thenThrow(new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST));
        mvc.perform(get("/admin/analytics").param("days", "14")).andExpect(status().isBadRequest());
    }
}
