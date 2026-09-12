package com.luyenladau.domain.interview.service;

import com.luyenladau.common.dto.request.interview.StartInterviewSessionRequest;
import com.luyenladau.common.dto.request.interview.SubmitTurnRequest;
import com.luyenladau.common.dto.resposne.ai.InterviewFinalizeAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewStartAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewTurnAiResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewFeedbackResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewSessionDetailResponse;
import com.luyenladau.common.dto.resposne.interview.SessionMessageResponse;
import com.luyenladau.domain.interview.entity.InterviewSession;
import com.luyenladau.domain.interview.entity.Persona;
import com.luyenladau.domain.interview.entity.SessionFeedback;
import com.luyenladau.domain.interview.entity.SessionMessage;
import com.luyenladau.domain.interview.enums.MessageSender;
import com.luyenladau.domain.interview.enums.SeniorityLevel;
import com.luyenladau.domain.interview.enums.SessionStatus;
import com.luyenladau.domain.interview.repository.InterviewSessionRepository;
import com.luyenladau.domain.interview.repository.PersonaRepository;
import com.luyenladau.domain.interview.repository.SessionFeedbackRepository;
import com.luyenladau.domain.interview.repository.SessionMessageRepository;
import com.luyenladau.integration.ai.client.AiFeginClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceTest {

    @Mock
    private InterviewSessionRepository sessionRepository;

    @Mock
    private SessionMessageRepository messageRepository;

    @Mock
    private SessionFeedbackRepository feedbackRepository;

    @Mock
    private PersonaRepository personaRepository;

    @Mock
    private AiFeginClient aiFeignClient;

    @InjectMocks
    private InterviewService interviewService;

    private Persona testPersona;
    private InterviewSession testSession;
    private UUID sessionId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        sessionId = UUID.randomUUID();
        userId = UUID.randomUUID();

        testPersona = Persona.builder()
                .id(1)
                .code("STRICT_TECH_LEAD")
                .name("Strict Tech Lead")
                .description("Strict technical lead persona")
                .systemPrompt("System prompt")
                .build();

        testSession = InterviewSession.builder()
                .id(sessionId)
                .userId(userId)
                .persona(testPersona)
                .targetRole("Backend Engineer")
                .seniorityLevel(SeniorityLevel.SENIOR)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("startSession - Success with AI Microservice response")
    void testStartSession_Success() {
        StartInterviewSessionRequest request = StartInterviewSessionRequest.builder()
                .userId(userId)
                .personaCode("STRICT_TECH_LEAD")
                .targetRole("Backend Engineer")
                .seniorityLevel(SeniorityLevel.SENIOR)
                .build();

        InterviewStartAiResponse aiResponse = InterviewStartAiResponse.builder()
                .status("success")
                .greeting("Chào bạn.")
                .firstQuestion("Hãy giới thiệu bản thân?")
                .build();

        when(personaRepository.findByCode("STRICT_TECH_LEAD")).thenReturn(Optional.of(testPersona));
        when(sessionRepository.save(any(InterviewSession.class))).thenReturn(testSession);
        when(aiFeignClient.startInterviewSession(any())).thenReturn(aiResponse);

        InterviewSessionDetailResponse result = interviewService.startSession(request);

        assertNotNull(result);
        assertEquals(sessionId, result.getSessionId());
        assertEquals(userId, result.getUserId());
        assertEquals("STRICT_TECH_LEAD", result.getPersonaCode());
        assertEquals(1, result.getMessages().size());
        assertTrue(result.getMessages().get(0).getContent().contains("Chào bạn."));
        verify(sessionRepository, times(1)).save(any(InterviewSession.class));
        verify(messageRepository, times(1)).save(any(SessionMessage.class));
    }

    @Test
    @DisplayName("startSession - Fallback handling when AI Microservice throws Exception")
    void testStartSession_AiFallback() {
        StartInterviewSessionRequest request = StartInterviewSessionRequest.builder()
                .userId(userId)
                .personaCode("STRICT_TECH_LEAD")
                .targetRole("Backend Engineer")
                .seniorityLevel(SeniorityLevel.SENIOR)
                .build();

        when(personaRepository.findByCode("STRICT_TECH_LEAD")).thenReturn(Optional.of(testPersona));
        when(sessionRepository.save(any(InterviewSession.class))).thenReturn(testSession);
        when(aiFeignClient.startInterviewSession(any())).thenThrow(new RuntimeException("Connection refused"));

        InterviewSessionDetailResponse result = interviewService.startSession(request);

        assertNotNull(result);
        assertEquals(sessionId, result.getSessionId());
        assertEquals(1, result.getMessages().size());
        assertTrue(result.getMessages().get(0).getContent().contains("Backend Engineer"));
    }

    @Test
    @DisplayName("submitTurn - Success processing user turn")
    void testSubmitTurn_Success() {
        SubmitTurnRequest request = SubmitTurnRequest.builder()
                .candidateAnswer("Tôi có 3 năm kinh nghiệm làm Java Spring Boot.")
                .build();

        InterviewTurnAiResponse aiResponse = InterviewTurnAiResponse.builder()
                .status("success")
                .personaUsed("STRICT_TECH_LEAD")
                .interviewerReply("Rất tốt, bạn có thể nói về Spring Security?")
                .isFollowup(true)
                .build();

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(testSession));
        when(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId)).thenReturn(Collections.emptyList());
        when(aiFeignClient.processInterviewTurn(any())).thenReturn(aiResponse);

        SessionMessage savedReply = SessionMessage.builder()
                .id(1L)
                .session(testSession)
                .sender(MessageSender.PERSONA)
                .content("Rất tốt, bạn có thể nói về Spring Security?")
                .turnIndex(1)
                .createdAt(Instant.now())
                .build();
        when(messageRepository.save(any(SessionMessage.class))).thenReturn(savedReply);

        SessionMessageResponse response = interviewService.submitTurn(sessionId, request);

        assertNotNull(response);
        assertEquals("Rất tốt, bạn có thể nói về Spring Security?", response.getContent());
        assertEquals(MessageSender.PERSONA, response.getSender());
        verify(messageRepository, times(2)).save(any(SessionMessage.class));
    }

    @Test
    @DisplayName("finishSession - Success finalizing session feedback")
    void testFinishSession_Success() {
        InterviewFinalizeAiResponse.FinalizeData data = InterviewFinalizeAiResponse.FinalizeData.builder()
                .overallScore(BigDecimal.valueOf(85.0))
                .overallRating("Tốt / Khá")
                .strengths(List.of("Nắm vững Java core"))
                .weaknesses(List.of("Cần cải thiện SQL query optimization"))
                .recommendations(List.of("Thực hành thêm LeetCode"))
                .summaryComment("Phỏng vấn thành công")
                .build();

        InterviewFinalizeAiResponse aiResponse = InterviewFinalizeAiResponse.builder()
                .status("success")
                .data(data)
                .build();

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(testSession));
        when(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId)).thenReturn(Collections.emptyList());
        when(aiFeignClient.finalizeInterviewFeedback(any())).thenReturn(aiResponse);

        SessionFeedback savedFeedback = SessionFeedback.builder()
                .id(UUID.randomUUID())
                .session(testSession)
                .overallScore(BigDecimal.valueOf(85.0))
                .overallRating("Tốt / Khá")
                .strengths("Nắm vững Java core")
                .weaknesses("Cần cải thiện SQL query optimization")
                .recommendations("Thực hành thêm LeetCode")
                .summaryComment("Phỏng vấn thành công")
                .createdAt(Instant.now())
                .build();
        when(feedbackRepository.save(any(SessionFeedback.class))).thenReturn(savedFeedback);

        InterviewFeedbackResponse response = interviewService.finishSession(sessionId);

        assertNotNull(response);
        assertEquals(BigDecimal.valueOf(85.0), response.getOverallScore());
        assertEquals("Tốt / Khá", response.getOverallRating());
        assertEquals(SessionStatus.COMPLETED, testSession.getStatus());
        verify(sessionRepository, times(1)).save(testSession);
        verify(feedbackRepository, times(1)).save(any(SessionFeedback.class));
    }

    @Test
    @DisplayName("finishSession - Idempotent, returns existing feedback without calling AI again")
    void testFinishSession_AlreadyEvaluated_ReturnsExisting() {
        SessionFeedback existingFeedback = SessionFeedback.builder()
                .id(UUID.randomUUID())
                .session(testSession)
                .overallScore(BigDecimal.valueOf(90.0))
                .overallRating("Xuất sắc")
                .strengths("Kỹ năng tốt")
                .summaryComment("Hoàn thành trước đó")
                .createdAt(Instant.now())
                .build();

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(testSession));
        when(feedbackRepository.findBySessionId(sessionId)).thenReturn(Optional.of(existingFeedback));

        InterviewFeedbackResponse response = interviewService.finishSession(sessionId);

        assertNotNull(response);
        assertEquals(BigDecimal.valueOf(90.0), response.getOverallScore());
        assertEquals("Xuất sắc", response.getOverallRating());
        verify(aiFeignClient, never()).finalizeInterviewFeedback(any());
        verify(feedbackRepository, never()).save(any(SessionFeedback.class));
    }

    @Test
    @DisplayName("getSessionDetail - Returns full history")
    void testGetSessionDetail() {
        SessionMessage msg = SessionMessage.builder()
                .id(1L)
                .session(testSession)
                .sender(MessageSender.PERSONA)
                .content("Greeting")
                .turnIndex(0)
                .createdAt(Instant.now())
                .build();

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(testSession));
        when(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId)).thenReturn(List.of(msg));

        InterviewSessionDetailResponse response = interviewService.getSessionDetail(sessionId);

        assertNotNull(response);
        assertEquals(sessionId, response.getSessionId());
        assertEquals(1, response.getMessages().size());
        assertEquals("Greeting", response.getMessages().get(0).getContent());
    }
}
