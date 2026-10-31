package com.luyenladau.domain.interview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.config.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.evaluation.controller.EvaluationController;
import com.luyenladau.domain.evaluation.service.EvaluationService;
import com.luyenladau.domain.interview.controller.InterviewController;
import com.luyenladau.domain.interview.service.InterviewService;
import com.luyenladau.integration.ai.client.AiAccessService;
import com.luyenladau.common.dto.resposne.interview.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@WebMvcTest(value = {InterviewController.class, EvaluationController.class}, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class InterviewHttpSecurityTest {
    @org.springframework.boot.test.mock.mockito.MockBean com.luyenladau.config.RedisRateLimiter rateLimiter;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockBean InterviewService interviews;
    @MockBean EvaluationService evaluations;
    @MockBean CurrentUserService currentUser;
    @MockBean AiAccessService access;
    @MockBean InterviewExecutor executor;
    @MockBean RestClient ai;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService userDetails;

    @Test void anonymousCvInterviewAndDashboardRequestsAre401() throws Exception {
        for (String path : List.of("/evaluations/cv/history", "/evaluations/cv/" + UUID.randomUUID(),
                "/interviews/history", "/interviews/attempts", "/interviews/attempt-groups", "/api/interviews/attempt-groups", "/interviews/" + UUID.randomUUID(), "/interviews/ai-access", "/dashboard/overview", "/auth/me")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(interviews, evaluations, currentUser);
    }
    @Test void publicPersonaCatalogueRemainsReadable() throws Exception {
        when(interviews.getAllPersonas()).thenReturn(List.of());
        mvc.perform(get("/interviews/personas")).andExpect(status().isOk());
    }
    @Test @WithMockUser
    void groupedHistoryUsesGroupPaginationAndDoesNotAcceptAnOwnerFromTheRequest() throws Exception {
        when(interviews.getAttemptGroups(1, 12)).thenReturn(org.springframework.data.domain.Page.empty());
        mvc.perform(get("/interviews/attempt-groups?page=1&size=12&userId=999")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.content").isArray());
        verify(interviews).getAttemptGroups(1, 12);
    }
    @Test void removedVoiceCallbackIsNotAnAnonymousWritePath() throws Exception {
        mvc.perform(post("/internal/interviews/" + UUID.randomUUID() + "/voice-events").header("X-Internal-API-Key", "old-key")
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"transcript\",\"sender\":\"PERSONA\",\"text\":\"forged\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(interviews);
    }
    @Test void anonymousRetryIsUnauthorized() throws Exception {
        mvc.perform(post("/interviews/" + UUID.randomUUID() + "/retry").contentType(MediaType.APPLICATION_JSON)
                .content("{\"startRequestId\":\"" + UUID.randomUUID() + "\"}")).andExpect(status().isUnauthorized());
        verifyNoInteractions(interviews);
    }
    @Test @WithMockUser
    void retryRequiresRequestIdAndDelegatesOwnedSourceOnly() throws Exception {
        UUID source = UUID.randomUUID(), request = UUID.randomUUID();
        mvc.perform(post("/interviews/" + source + "/retry").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(interviews);
        when(interviews.retrySession(source, request)).thenReturn(InterviewSessionDetailResponse.builder()
                .sessionId(UUID.randomUUID()).retryOfSessionId(source).build());
        mvc.perform(post("/interviews/" + source + "/retry").contentType(MediaType.APPLICATION_JSON)
                .content("{\"startRequestId\":\"" + request + "\",\"userId\":123}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.retryOfSessionId").value(source.toString()));
        verify(interviews).retrySession(source, request);
    }
    @Test @WithMockUser(username="owner@example.com")
    void cvHistoryUsesOnlyAuthenticatedOwner() throws Exception {
        when(currentUser.requireId()).thenReturn(42L);
        when(evaluations.getCvEvaluationHistory(42L)).thenReturn(List.of());
        mvc.perform(get("/evaluations/cv/history")).andExpect(status().isOk());
        verify(evaluations).getCvEvaluationHistory(42L);
    }
    @Test void streamRemainsAuthenticatedDuringAsyncDispatch() throws Exception {
        var user = User.withUsername("owner@example.com").password("unused").roles("USER").build();
        when(jwt.validateToken("jwt-test")).thenReturn(true);
        when(jwt.extractUsername("jwt-test")).thenReturn(user.getUsername());
        when(userDetails.loadUserByUsername(user.getUsername())).thenReturn(user);
        when(jwt.isTokenValid("jwt-test", user)).thenReturn(true);
        when(currentUser.requireId()).thenReturn(42L);
        UUID id = UUID.randomUUID(), turn = UUID.randomUUID();
        when(interviews.getSessionDetail(id, 42L)).thenReturn(InterviewSessionDetailResponse.builder().sessionId(id).build());
        doAnswer(invocation -> { invocation.<Runnable>getArgument(0).run(); return null; }).when(executor).execute(any(Runnable.class));
        when(interviews.streamTurn(eq(id), any(), eq(42L), any())).thenReturn(SessionMessageResponse.builder()
                .id(2L).content("Saved reply").phase("normal").build());
        var response = mvc.perform(post("/interviews/" + id + "/turns/stream").header("Authorization", "Bearer jwt-test")
                .contentType(MediaType.APPLICATION_JSON).content("{\"candidateAnswer\":\"A B-tree index accelerates lookups.\",\"clientTurnId\":\"" + turn + "\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(response)).andExpect(status().isOk()).andExpect(content().string(containsString("Saved reply")));
        verify(interviews).streamTurn(eq(id), any(), eq(42L), any());
    }
}
