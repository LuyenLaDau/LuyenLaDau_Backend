package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.codeexecution.config.ExecutionLimits;
import com.luyenladau.domain.codeexecution.service.AdminProblemService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = AdminProblemController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class AdminProblemControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;

    @Autowired MockMvc mvc;
    @MockBean AdminProblemService problems;
    @MockBean ExecutionLimits limits;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;

    @Test void anonymousCannotReadAdminProblemDetails() throws Exception {
        mvc.perform(get("/admin/problems/1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(problems);
    }

    @ParameterizedTest @ValueSource(strings = {"GET", "POST", "PUT", "DELETE"})
    @WithMockUser(roles = "USER")
    void regularUserCannotAccessAnyAdminOperation(String method) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), "POST".equals(method) ? "/admin/problems" : "/admin/problems/1"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(problems);
    }

    @Test @WithMockUser(roles = "ADMIN") void adminCanReadTheConfiguredLimit() throws Exception {
        when(limits.getMaximumTimeLimitSeconds()).thenReturn(15);
        mvc.perform(get("/admin/problems/limits")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.maxTimeLimitSeconds").value(15));
    }

    @Test @WithMockUser(roles = "ADMIN") void rejectsBlankUpdatesBeforeCallingTheService() throws Exception {
        mvc.perform(put("/admin/problems/1").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\" \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(problems);
    }

    @Test @WithMockUser(roles = "ADMIN") void rejectsInvalidJsonFieldTypesAsBadRequest() throws Exception {
        mvc.perform(put("/admin/problems/1").contentType(MediaType.APPLICATION_JSON).content("{\"languages\":[]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(problems);
    }

    @Test @WithMockUser(roles = "ADMIN") void rejectsInvalidNestedLanguageFields() throws Exception {
        mvc.perform(put("/admin/problems/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"languages\":{\"python\":{\"code\":\"\"}}}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(problems);
    }
}
