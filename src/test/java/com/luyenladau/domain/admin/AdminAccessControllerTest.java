package com.luyenladau.domain.admin;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.controller.AdminUserController;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.admin.controller.AdminOperationsController;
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

@WebMvcTest(value={AdminUserController.class, AdminOperationsController.class}, properties={"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class AdminAccessControllerTest {
    @Autowired MockMvc mvc;
    @MockBean AdminUserService users;
    @MockBean AdminOperationsService operations;
    @MockBean AdminServicesService services;
    @MockBean AdminAuditRepository audit;
    @MockBean AccountEmailJobRepository jobs;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService details;
    @MockBean RedisRateLimiter rateLimiter;

    @Test void anonymousCannotReadAdministrationData() throws Exception {
        mvc.perform(get("/admin/overview")).andExpect(status().isUnauthorized());
        verifyNoInteractions(operations);
    }
    @ParameterizedTest @ValueSource(strings={"/admin/users", "/admin/users/statistics", "/admin/overview", "/admin/services", "/admin/audit", "/admin/mail-jobs"})
    @WithMockUser(roles="USER") void regularUserCannotReadAnyAdministrationData(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isForbidden());
        verifyNoInteractions(users, operations, services, audit, jobs);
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
}
