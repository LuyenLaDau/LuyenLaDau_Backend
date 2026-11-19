package com.luyenladau.domain.interview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.resposne.interview.InterviewSessionDetailResponse;
import com.luyenladau.common.exception.*;
import com.luyenladau.config.*;
import com.luyenladau.domain.auth.service.*;
import com.luyenladau.domain.interview.controller.TranscriptionController;
import com.luyenladau.domain.interview.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = TranscriptionController.class, properties = {"debug=false", "logging.level.root=WARN"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class})
class TranscriptionControllerTest {
    @Autowired MockMvc mvc;
    @MockBean InterviewService interviews;
    @MockBean CurrentUserService currentUser;
    @MockBean TranscriptionService transcriptions;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;
    @MockBean com.luyenladau.domain.admin.service.AdminAuditService audit;
    @MockBean RedisRateLimiter rateLimiter;
    private final UUID id = UUID.randomUUID();
    private MockMultipartFile audio() { return new MockMultipartFile("file", "recording.webm", "audio/webm", new byte[]{1, 2, 3}); }

    @Test
    void anonymousCannotTranscribe() throws Exception {
        mvc.perform(multipart("/interviews/" + id + "/transcriptions").file(audio()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(interviews, transcriptions);
    }

    @Test @WithMockUser
    void foreignSessionCannotReachAi() throws Exception {
        when(currentUser.requireId()).thenReturn(7L);
        when(interviews.getSessionDetail(id, 7L)).thenThrow(new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
        mvc.perform(multipart("/api/interviews/" + id + "/transcriptions").file(audio()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(transcriptions);
    }

    @Test @WithMockUser
    void ownerGetsTranscriptUsingSessionLanguageWithoutSubmittingTurn() throws Exception {
        when(currentUser.requireId()).thenReturn(7L);
        when(interviews.getSessionDetail(id, 7L)).thenReturn(InterviewSessionDetailResponse.builder().language("vi").build());
        when(transcriptions.transcribe(any(), eq("vi"))).thenReturn(new ObjectMapper().readTree("{\"text\":\"API answer\"}"));
        mvc.perform(multipart("/interviews/" + id + "/transcriptions").file(audio()).param("language", "en"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.text").value("API answer"));
        verify(interviews).getSessionDetail(id, 7L);
        verifyNoMoreInteractions(interviews);
    }

    @Test @WithMockUser
    void busyWorkerRemainsRetryable() throws Exception {
        when(currentUser.requireId()).thenReturn(7L);
        when(interviews.getSessionDetail(id, 7L)).thenReturn(InterviewSessionDetailResponse.builder().language("vi").build());
        when(transcriptions.transcribe(any(), eq("vi"))).thenThrow(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "Transcription is busy"));
        mvc.perform(multipart("/interviews/" + id + "/transcriptions").file(audio()))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.message").value("Transcription is busy"));
    }
}
