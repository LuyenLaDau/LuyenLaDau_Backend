package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.service.CustomUserDetailsService;
import com.luyenladau.domain.auth.service.JwtService;
import com.luyenladau.domain.codeexecution.service.SubmissionService;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = SubmissionController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class SubmissionControllerSecurityTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;
    @MockBean CodeExecutionQuota codeExecutionQuota;

    @Autowired MockMvc mvc;
    @MockBean SubmissionService submissions;
    @MockBean UserRepository users;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;

    @Test
    void anonymousDetailRequestRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/submissions/id")).andExpect(status().isUnauthorized());
        verifyNoInteractions(submissions);
    }

    @Test
    @WithMockUser(username = "owner@example.com")
    void detailRequestPassesTheAuthenticatedOwnerId() throws Exception {
        when(users.findByEmail("owner@example.com")).thenReturn(Optional.of(User.builder().id(10L).build()));
        when(submissions.getSubmission("id", 10L)).thenReturn(SubmissionResponse.builder().id("id").build());
        mvc.perform(get("/api/submissions/id")).andExpect(status().isOk());
        verify(submissions).getSubmission("id", 10L);
    }
}
