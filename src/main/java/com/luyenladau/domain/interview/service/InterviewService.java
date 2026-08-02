package com.luyenladau.domain.interview.service;

import com.luyenladau.common.dto.request.ai.InterviewFinalizeAiRequest;
import com.luyenladau.common.dto.request.ai.InterviewStartAiRequest;
import com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest;
import com.luyenladau.common.dto.request.ai.TurnMessageDto;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InterviewService {

    private final InterviewSessionRepository sessionRepository;
    private final SessionMessageRepository messageRepository;
    private final SessionFeedbackRepository feedbackRepository;
    private final PersonaRepository personaRepository;
    private final AiFeginClient aiFeignClient;

    @Transactional
    public InterviewSessionDetailResponse startSession(StartInterviewSessionRequest request) {
        String personaCode = request.getPersonaCode() != null ? request.getPersonaCode() : "STRICT_TECH_LEAD";
        Persona persona = personaRepository.findByCode(personaCode)
                .orElseGet(() -> personaRepository.save(Persona.builder()
                        .code(personaCode)
                        .name(personaCode.replace("_", " "))
                        .description("Default Persona")
                        .systemPrompt("Default system prompt")
                        .build()));

        String targetRole = request.getTargetRole() != null ? request.getTargetRole() : "Backend Software Engineer";
        SeniorityLevel seniorityLevel = request.getSeniorityLevel() != null ? request.getSeniorityLevel() : SeniorityLevel.JUNIOR;

        InterviewSession session = InterviewSession.builder()
                .userId(request.getUserId() != null ? request.getUserId() : UUID.randomUUID())
                .persona(persona)
                .cvId(request.getCvId())
                .jdId(request.getJdId())
                .targetRole(targetRole)
                .seniorityLevel(seniorityLevel)
                .status(SessionStatus.IN_PROGRESS)
                .startedAt(Instant.now())
                .build();

        session = sessionRepository.save(session);

        // Call AI Microservice
        InterviewStartAiRequest aiRequest = InterviewStartAiRequest.builder()
                .persona(personaCode.toLowerCase())
                .targetRole(targetRole)
                .seniorityLevel(seniorityLevel.name().toLowerCase())
                .build();

        InterviewStartAiResponse aiResponse = aiFeignClient.startInterviewSession(aiRequest);

        String initialText = aiResponse.getGreeting() + "\n\n" + aiResponse.getFirstQuestion();

        SessionMessage firstMessage = SessionMessage.builder()
                .session(session)
                .sender(MessageSender.PERSONA)
                .content(initialText)
                .turnIndex(0)
                .createdAt(Instant.now())
                .build();

        messageRepository.save(firstMessage);

        SessionMessageResponse msgDto = SessionMessageResponse.builder()
                .id(firstMessage.getId())
                .sender(firstMessage.getSender())
                .content(firstMessage.getContent())
                .turnIndex(firstMessage.getTurnIndex())
                .createdAt(firstMessage.getCreatedAt())
                .build();

        return InterviewSessionDetailResponse.builder()
                .sessionId(session.getId())
                .userId(session.getUserId())
                .personaCode(persona.getCode())
                .personaName(persona.getName())
                .targetRole(session.getTargetRole())
                .seniorityLevel(session.getSeniorityLevel())
                .status(session.getStatus())
                .startedAt(session.getStartedAt())
                .messages(List.of(msgDto))
                .build();
    }

    @Transactional
    public SessionMessageResponse submitTurn(UUID sessionId, SubmitTurnRequest request) {
        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên phỏng vấn id: " + sessionId));

        if (session.getStatus() != SessionStatus.IN_PROGRESS) {
            throw new IllegalStateException("Buổi phỏng vấn này đã kết thúc hoặc bị hủy.");
        }

        List<SessionMessage> existingMessages = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
        int userTurnIndex = existingMessages.size();

        // 1. Save Candidate Answer
        SessionMessage userMessage = SessionMessage.builder()
                .session(session)
                .sender(MessageSender.USER)
                .content(request.getCandidateAnswer())
                .turnIndex(userTurnIndex)
                .createdAt(Instant.now())
                .build();
        messageRepository.save(userMessage);

        // 2. Prepare History for AI
        List<TurnMessageDto> history = existingMessages.stream()
                .map(m -> TurnMessageDto.builder()
                        .sender(m.getSender().name().toLowerCase())
                        .content(m.getContent())
                        .build())
                .collect(Collectors.toList());

        String role = session.getTargetRole() != null ? session.getTargetRole() : "Backend Software Engineer";
        String level = session.getSeniorityLevel() != null ? session.getSeniorityLevel().name().toLowerCase() : "junior";

        // 3. Call AI Microservice
        InterviewTurnAiRequest aiRequest = InterviewTurnAiRequest.builder()
                .persona(session.getPersona().getCode().toLowerCase())
                .targetRole(role)
                .seniorityLevel(level)
                .history(history)
                .candidateAnswer(request.getCandidateAnswer())
                .build();

        InterviewTurnAiResponse aiResponse = aiFeignClient.processInterviewTurn(aiRequest);

        // 4. Save Persona Response
        SessionMessage personaReply = SessionMessage.builder()
                .session(session)
                .sender(MessageSender.PERSONA)
                .content(aiResponse.getInterviewerReply())
                .turnIndex(userTurnIndex + 1)
                .createdAt(Instant.now())
                .build();

        personaReply = messageRepository.save(personaReply);

        return SessionMessageResponse.builder()
                .id(personaReply.getId())
                .sender(personaReply.getSender())
                .content(personaReply.getContent())
                .turnIndex(personaReply.getTurnIndex())
                .createdAt(personaReply.getCreatedAt())
                .build();
    }

    @Transactional
    public InterviewFeedbackResponse finishSession(UUID sessionId) {
        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên phỏng vấn id: " + sessionId));

        session.setStatus(SessionStatus.COMPLETED);
        session.setEndedAt(Instant.now());
        sessionRepository.save(session);

        List<SessionMessage> historyMessages = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
        List<TurnMessageDto> history = historyMessages.stream()
                .map(m -> TurnMessageDto.builder()
                        .sender(m.getSender().name().toLowerCase())
                        .content(m.getContent())
                        .build())
                .collect(Collectors.toList());

        String role = session.getTargetRole() != null ? session.getTargetRole() : "Backend Software Engineer";
        String level = session.getSeniorityLevel() != null ? session.getSeniorityLevel().name().toLowerCase() : "junior";

        InterviewFinalizeAiRequest aiRequest = InterviewFinalizeAiRequest.builder()
                .persona(session.getPersona().getCode().toLowerCase())
                .targetRole(role)
                .seniorityLevel(level)
                .history(history)
                .build();

        InterviewFinalizeAiResponse aiResponse = aiFeignClient.finalizeInterviewFeedback(aiRequest);
        InterviewFinalizeAiResponse.FinalizeData data = aiResponse.getData();

        String strengthsStr = data.getStrengths() != null ? String.join("\n- ", data.getStrengths()) : "";
        String weaknessesStr = data.getWeaknesses() != null ? String.join("\n- ", data.getWeaknesses()) : "";
        String recsStr = data.getRecommendations() != null ? String.join("\n- ", data.getRecommendations()) : "";

        SessionFeedback feedback = SessionFeedback.builder()
                .session(session)
                .overallScore(data.getOverallScore())
                .overallRating(data.getOverallRating())
                .strengths(strengthsStr)
                .weaknesses(weaknessesStr)
                .recommendations(recsStr)
                .summaryComment(data.getSummaryComment())
                .createdAt(Instant.now())
                .build();

        feedback = feedbackRepository.save(feedback);

        return InterviewFeedbackResponse.builder()
                .feedbackId(feedback.getId())
                .sessionId(session.getId())
                .overallScore(feedback.getOverallScore())
                .overallRating(feedback.getOverallRating())
                .strengths(feedback.getStrengths())
                .weaknesses(feedback.getWeaknesses())
                .recommendations(feedback.getRecommendations())
                .summaryComment(feedback.getSummaryComment())
                .createdAt(feedback.getCreatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public InterviewSessionDetailResponse getSessionDetail(UUID sessionId) {
        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiên phỏng vấn id: " + sessionId));

        List<SessionMessage> messages = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
        List<SessionMessageResponse> msgDtos = messages.stream()
                .map(m -> SessionMessageResponse.builder()
                        .id(m.getId())
                        .sender(m.getSender())
                        .content(m.getContent())
                        .turnIndex(m.getTurnIndex())
                        .createdAt(m.getCreatedAt())
                        .build())
                .collect(Collectors.toList());

        return InterviewSessionDetailResponse.builder()
                .sessionId(session.getId())
                .userId(session.getUserId())
                .personaCode(session.getPersona().getCode())
                .personaName(session.getPersona().getName())
                .targetRole(session.getTargetRole())
                .seniorityLevel(session.getSeniorityLevel())
                .status(session.getStatus())
                .startedAt(session.getStartedAt())
                .endedAt(session.getEndedAt())
                .messages(msgDtos)
                .build();
    }

    @Transactional(readOnly = true)
    public InterviewFeedbackResponse getSessionFeedback(UUID sessionId) {
        SessionFeedback feedback = feedbackRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Chưa có kết quả đánh giá cho phiên id: " + sessionId));

        return InterviewFeedbackResponse.builder()
                .feedbackId(feedback.getId())
                .sessionId(sessionId)
                .overallScore(feedback.getOverallScore())
                .overallRating(feedback.getOverallRating())
                .strengths(feedback.getStrengths())
                .weaknesses(feedback.getWeaknesses())
                .recommendations(feedback.getRecommendations())
                .summaryComment(feedback.getSummaryComment())
                .createdAt(feedback.getCreatedAt())
                .build();
    }
}
