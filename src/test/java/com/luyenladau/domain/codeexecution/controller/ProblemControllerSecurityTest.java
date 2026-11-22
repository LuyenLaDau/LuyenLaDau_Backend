package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.config.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.service.CustomUserDetailsService;
import com.luyenladau.domain.auth.service.JwtService;
import com.luyenladau.domain.codeexecution.service.JudgeService;
import com.luyenladau.domain.codeexecution.service.ProblemService;
import com.luyenladau.common.dto.request.codeexecution.RunCodeRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Optional;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = ProblemController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class ProblemControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean ProblemService problems;
    @MockBean JudgeService judge;
    @MockBean UserRepository users;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;
    @MockBean RedisRateLimiter rateLimiter;
    @MockBean CodeExecutionQuota codeExecutionQuota;

    @Test void executionAndHistoryRequireAuthentication() throws Exception {
        mvc.perform(post("/api/problems/1/run").contentType(MediaType.APPLICATION_JSON)
                .content("{\"language\":\"python\",\"code\":\"pass\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/problems/1/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"language\":\"python\",\"code\":\"pass\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/problems/1/submissions")).andExpect(status().isUnauthorized());
        verifyNoInteractions(judge);
    }

    @Test @WithMockUser(username = "owner@example.test")
    void pathAndAuthenticatedUserOverrideClientSuppliedIdentity() throws Exception {
        when(users.findByEmail("owner@example.test")).thenReturn(Optional.of(User.builder().id(10L).build()));
        mvc.perform(post("/api/problems/1/run").contentType(MediaType.APPLICATION_JSON)
                .header("X-Forwarded-For", "203.0.113.9")
                .content("{\"problemId\":99,\"userId\":20,\"language\":\"python\",\"code\":\"pass\"}"))
                .andExpect(status().isOk());
        verify(judge).runCode(argThat((RunCodeRequest request) -> request.getProblemId() == 1L), eq(10L), eq("127.0.0.1"));
    }

    @Test @WithMockUser(username = "missing@example.test")
    void missingAccountCannotExecuteOrReadHistory() throws Exception {
        mvc.perform(post("/api/problems/1/run").contentType(MediaType.APPLICATION_JSON)
                .content("{\"language\":\"python\",\"code\":\"pass\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/problems/1/submissions")).andExpect(status().isUnauthorized());
        verifyNoInteractions(judge);
    }

    @Test void invalidPaginationReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/problems").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/problems").param("size", "0")).andExpect(status().isBadRequest());
        verifyNoInteractions(problems);
    }

    @Test void anonymousDetailDoesNotReceiveHistoricalOwnerAccess() throws Exception {
        mvc.perform(get("/api/problems/1")).andExpect(status().isOk());
        verify(problems).getProblemDetail(1L,null);
    }

    @Test @WithMockUser(username="owner@example.test")
    void historicalDetailUsesAuthenticatedOwnerInsteadOfQueryIdentity() throws Exception {
        when(users.findByEmail("owner@example.test")).thenReturn(Optional.of(User.builder().id(10L).build()));
        mvc.perform(get("/api/problems/1").param("userId","20")).andExpect(status().isOk());
        verify(problems).getProblemDetail(1L,10L);
    }

    @Test @WithMockUser(username = "owner@example.test")
    void blankSourceIsRejectedBeforeExecution() throws Exception {
        mvc.perform(post("/api/problems/1/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"language\":\"python\",\"code\":\" \"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(judge);
    }
}
