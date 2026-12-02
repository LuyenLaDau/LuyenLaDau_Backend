package com.luyenladau.domain.interview.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.luyenladau.common.dto.request.ai.*;
import com.luyenladau.common.dto.request.interview.*;
import com.luyenladau.common.dto.resposne.ai.*;
import com.luyenladau.common.dto.resposne.interview.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.service.CurrentUserService;
import com.luyenladau.domain.interview.entity.*;
import com.luyenladau.domain.interview.enums.*;
import com.luyenladau.domain.interview.repository.*;
import com.luyenladau.integration.ai.client.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class InterviewService {
    @org.springframework.beans.factory.annotation.Value("${app.trials.test-mode:false}")
    private boolean trialTestMode;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final InterviewSessionRepository sessionRepository;
    private final SessionMessageRepository messageRepository;
    private final SessionFeedbackRepository feedbackRepository;
    private final PersonaRepository personaRepository;
    private final AiFeginClient aiFeignClient;
    private final CurrentUserService currentUser;
    private final TransactionTemplate transactions;
    private final AiStreamClient streams;

    private InterviewSession owned(UUID id, Long userId) {
        return sessionRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
    }

    private InterviewSession locked(UUID id, Long userId) {
        return sessionRepository.findOwnedForUpdate(id, userId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
    }
    private InterviewSession guestLocked(UUID id, UUID guestId) {
        return sessionRepository.findGuestOwnedForUpdate(id, guestId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
    }

    @Transactional
    public InterviewSessionDetailResponse startSession(StartInterviewSessionRequest request) {
        Long owner = currentUser.requireId();
        if (request.getStartRequestId() != null) {
            var prior = sessionRepository.findByStartRequestIdAndUserId(request.getStartRequestId(), owner);
            if (prior.isPresent()) return detail(prior.get());
        }
        var persona = personaRepository.findByCode(request.getPersonaCode())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST));
        String context = Objects.toString(request.getJobDescription(), "");
        if (request.getPlainTextNotes() != null) context += "\n" + request.getPlainTextNotes();
        if (request.getFocusAreas() != null && !request.getFocusAreas().isEmpty()) {
            context += "\nInterview focus: " + String.join(", ", request.getFocusAreas());
        }
        var session = InterviewSession.builder().userId(owner).persona(persona).startRequestId(request.getStartRequestId())
                .interviewMode(Objects.toString(request.getInterviewMode(), "chat"))
                .cvId(request.getCvId()).jdId(request.getJdId())
                .targetRole(request.getTargetRole() == null ? "Software Engineer" : request.getTargetRole())
                .seniorityLevel(request.getSeniorityLevel() == null ? SeniorityLevel.FRESHER : request.getSeniorityLevel())
                .jobDescription(context).cvMarkdown(request.getCvMarkdown())
                .durationMinutes(request.getDurationMinutes() == null ? 15 : request.getDurationMinutes())
                .language(request.getLanguage() == null ? "vi" : request.getLanguage())
                .strictMode(Boolean.TRUE.equals(request.getStrictMode())).status(SessionStatus.IN_PROGRESS).build();
        return openSession(session, List.of());
    }

    public InterviewSessionDetailResponse startTrialSession(StartInterviewSessionRequest request, UUID guestId) {
        if (guestId == null || request.getStartRequestId() == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        String inputHash;
        try { inputHash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(JSON.writeValueAsBytes(request))); }
        catch (Exception error) { throw new AppException(ErrorCode.INVALID_REQUEST); }
        var existing = sessionRepository.findByGuestId(guestId);
        if (existing.isPresent()) {
            var prior = existing.get();
            if (!request.getStartRequestId().equals(prior.getStartRequestId())) throw new AppException(ErrorCode.TRIAL_ALREADY_USED);
            if (!inputHash.equals(prior.getTrialInputHash())) throw new AppException(ErrorCode.TRIAL_REQUEST_CONFLICT);
            if ("SUCCEEDED".equals(prior.getTrialStatus())) return detail(prior);
            throw new AppException(ErrorCode.TRIAL_UNAVAILABLE);
        }
        var persona = personaRepository.findByCode(request.getPersonaCode()).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST));
        String context = Objects.toString(request.getJobDescription(), "");
        if (request.getFocusAreas() != null && !request.getFocusAreas().isEmpty()) context += "\nInterview focus: " + String.join(", ", request.getFocusAreas());
        var session = InterviewSession.builder().guestId(guestId).startRequestId(request.getStartRequestId()).trialInputHash(inputHash)
                .trialStatus("DISPATCHED").trialUpdatedAt(Instant.now()).persona(persona).interviewMode("chat")
                .targetRole(request.getTargetRole() == null ? "Software Engineer" : request.getTargetRole())
                .seniorityLevel(request.getSeniorityLevel() == null ? SeniorityLevel.FRESHER : request.getSeniorityLevel())
                .jobDescription(context).cvMarkdown(request.getCvMarkdown()).durationMinutes(10)
                .language(Objects.toString(request.getLanguage(), "vi")).strictMode(false).status(SessionStatus.IN_PROGRESS).build();
        try { session = sessionRepository.saveAndFlush(session); }
        catch (org.springframework.dao.DataIntegrityViolationException raced) { throw new AppException(ErrorCode.TRIAL_ALREADY_USED); }
        try {
            var detail = openSession(session, List.of());
            session.setTrialStatus("SUCCEEDED"); session.setTrialUpdatedAt(Instant.now()); sessionRepository.save(session);
            return detail;
        } catch (RuntimeException error) {
            session.setTrialStatus("UNKNOWN"); session.setTrialUpdatedAt(Instant.now()); sessionRepository.save(session);
            throw error;
        }
    }

    @Transactional(readOnly = true)
    public InterviewSessionDetailResponse getTrialSessionDetail(UUID id, UUID guestId) {
        var session = sessionRepository.findByIdAndGuestId(id, guestId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
        return detail(session);
    }

    @Transactional
    public InterviewSessionDetailResponse retrySession(UUID sourceId, UUID requestId) {
        Long owner = currentUser.requireId();
        // Serialize retries of one source and reuse a request after a network retry.
        var source = locked(sourceId, owner);
        var existing = sessionRepository.findByStartRequestIdAndUserId(requestId, owner);
        if (existing.isPresent()) {
            if (!sourceId.equals(existing.get().getRetryOfSessionId())) throw new AppException(ErrorCode.INVALID_REQUEST);
            return detail(existing.get());
        }
        if (source.getStatus() == SessionStatus.IN_PROGRESS) throw new AppException(ErrorCode.INTERVIEW_BUSY);
        var retry = InterviewSession.builder().userId(owner).persona(source.getPersona()).startRequestId(requestId)
                .interviewMode(Objects.toString(source.getInterviewMode(), "chat"))
                .retryOfSessionId(sourceId).cvId(source.getCvId()).jdId(source.getJdId())
                .targetRole(source.getTargetRole()).seniorityLevel(source.getSeniorityLevel())
                .jobDescription(source.getJobDescription()).cvMarkdown(source.getCvMarkdown())
                .durationMinutes(source.getDurationMinutes()).language(source.getLanguage())
                .strictMode(source.getStrictMode()).status(SessionStatus.IN_PROGRESS).build();
        var previousQuestions = messageRepository.findBySessionIdOrderByTurnIndexAsc(sourceId).stream()
                .filter(m -> m.getSender() == MessageSender.PERSONA && m.getContent() != null && !m.getContent().isBlank())
                .limit(8).map(m -> m.getContent().substring(0, Math.min(600, m.getContent().length()))).toList();
        return openSession(retry, previousQuestions);
    }

    private InterviewSessionDetailResponse openSession(InterviewSession session, List<String> previousQuestions) {
        InterviewStartAiResponse opening;
        try {
            opening = aiFeignClient.startInterviewSession(InterviewStartAiRequest.builder()
                    .persona(session.getPersona().getCode().toLowerCase(Locale.ROOT)).targetRole(session.getTargetRole())
                    .seniorityLevel(session.getSeniorityLevel().name().toLowerCase(Locale.ROOT))
                    .jobDescription(session.getJobDescription()).cvSummary(session.getCvMarkdown()).language(session.getLanguage())
                    .previousQuestions(previousQuestions).build());
        } catch (Exception e) { throw new AppException(ErrorCode.AI_UNAVAILABLE); }
        if (opening == null || !"success".equals(opening.getStatus()) || opening.getFirstQuestion() == null
                || opening.getFirstQuestion().isBlank()) throw new AppException(ErrorCode.AI_UNAVAILABLE);
        session.setStartedAt(Instant.now());
        session = sessionRepository.save(session);
        messageRepository.save(SessionMessage.builder().session(session).sender(MessageSender.PERSONA)
                .turnIndex(0).content((Objects.toString(opening.getGreeting(), "") + "\n\n" + opening.getFirstQuestion()).trim()).build());
        return detail(session);
    }

    private record Reservation(InterviewTurnAiRequest payload, SessionMessageResponse cached) {}

    private Reservation reserve(UUID sessionId, SubmitTurnRequest request, Long owner) {
        return transactions.execute(status -> {
            var session = locked(sessionId, owner);
            UUID turnId = request.getClientTurnId();
            if (turnId == null || request.getCandidateAnswer() == null || request.getCandidateAnswer().isBlank()
                    || request.getCandidateAnswer().length() > 6000) throw new AppException(ErrorCode.INVALID_REQUEST);
            var prior = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.PERSONA);
            if (prior.isPresent()) return new Reservation(null, message(prior.get()));
            if (session.getStatus() != SessionStatus.IN_PROGRESS || !Instant.now().isBefore(session.deadline())) {
                throw new AppException(ErrorCode.INTERVIEW_CLOSED);
            }
            if (session.getPendingTurnId() != null && session.getPendingTurnAt() != null
                    && session.getPendingTurnAt().isAfter(Instant.now().minusSeconds(330))) {
                throw new AppException(ErrorCode.INTERVIEW_BUSY);
            }
            var history = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
            var candidate = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER)
                    .orElseGet(() -> SessionMessage.builder().session(session).sender(MessageSender.USER)
                            .clientTurnId(turnId).turnIndex(history.stream().mapToInt(SessionMessage::getTurnIndex).max().orElse(-1) + 1).build());
            if ("CANCELLED".equals(candidate.getDeliveryStatus())) throw new AppException(ErrorCode.INTERVIEW_CLOSED);
            if (history.stream().anyMatch(m -> m.getSender() == MessageSender.USER && m.getContent() != null
                    && !m.getContent().isBlank() && m.getTurnIndex() > candidate.getTurnIndex())) {
                throw new AppException(ErrorCode.INVALID_REQUEST);
            }
            if (candidate.getContent() != null && !candidate.getContent().equals(request.getCandidateAnswer())) {
                throw new AppException(ErrorCode.INVALID_REQUEST);
            }
            candidate.setContent(request.getCandidateAnswer());
            candidate.setDeliveryStatus("PENDING");
            messageRepository.save(candidate); // Commit the user's answer before calling the AI.
            session.setPendingTurnId(turnId);
            session.setPendingTurnAt(Instant.now());
            sessionRepository.save(session);
            int remaining = Math.max(0, (int) java.time.Duration.between(Instant.now(), session.deadline()).getSeconds());
            String phase = Boolean.TRUE.equals(session.getLastQuestionAsked()) ? "wrap_up" : remaining <= 180 ? "last_question" : "normal";
            var payload = InterviewTurnAiRequest.builder().sessionId(sessionId.toString()).language(session.getLanguage())
                    .persona(session.getPersona().getCode().toLowerCase(Locale.ROOT)).targetRole(session.getTargetRole())
                    .seniorityLevel(session.getSeniorityLevel().name().toLowerCase(Locale.ROOT))
                    .candidateAnswer(request.getCandidateAnswer()).jobDescription(session.getJobDescription())
                    .contextDocuments(session.getCvMarkdown() == null ? List.of() : List.of(session.getCvMarkdown()))
                    .phase(phase).remainingSeconds(remaining)
                    .history(history.stream().filter(m -> !turnId.equals(m.getClientTurnId()) && m.getContent() != null && !m.getContent().isBlank())
                            .map(m -> TurnMessageDto.builder().sender(m.getSender().name().toLowerCase(Locale.ROOT)).content(m.getContent()).build()).toList())
                    .build();
            return new Reservation(payload, null);
        });
    }

    private Reservation reserveTrial(UUID sessionId, SubmitTurnRequest request, UUID guestId) {
        return transactions.execute(status -> {
            var session = guestLocked(sessionId, guestId);
            UUID turnId = request.getClientTurnId();
            if (turnId == null || request.getCandidateAnswer() == null || request.getCandidateAnswer().isBlank()
                    || request.getCandidateAnswer().length() > 4000) throw new AppException(ErrorCode.INVALID_REQUEST);
            var prior = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.PERSONA);
            if (prior.isPresent()) return new Reservation(null, message(prior.get()));
            if (session.getStatus() != SessionStatus.IN_PROGRESS || !Instant.now().isBefore(session.deadline())) {
                log.info("Trial interview stopped: sessionId={}, status={}, deadline={}, reason={}", sessionId,
                        session.getStatus(), session.deadline(), Instant.now().isBefore(session.deadline()) ? "session_closed" : "time_limit_reached");
                throw new AppException(ErrorCode.INTERVIEW_CLOSED);
            }
            var history = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
            if (history.stream().anyMatch(m -> "UNKNOWN".equals(m.getDeliveryStatus())))
                throw new AppException(ErrorCode.TRIAL_UNAVAILABLE);
            long answerCount = history.stream().filter(m -> m.getSender() == MessageSender.USER && m.getContent() != null && !m.getContent().isBlank()).count();
            if (!trialTestMode && answerCount >= 5) throw new AppException(ErrorCode.INTERVIEW_CLOSED);
            if (session.getPendingTurnId() != null && session.getPendingTurnAt() != null
                    && session.getPendingTurnAt().isAfter(Instant.now().minusSeconds(330))) throw new AppException(ErrorCode.INTERVIEW_BUSY);
            var candidate = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER)
                    .orElseGet(() -> SessionMessage.builder().session(session).sender(MessageSender.USER).clientTurnId(turnId)
                            .turnIndex(history.stream().mapToInt(SessionMessage::getTurnIndex).max().orElse(-1) + 1).build());
            if ("CANCELLED".equals(candidate.getDeliveryStatus()) || (candidate.getContent() != null && !candidate.getContent().equals(request.getCandidateAnswer())))
                throw new AppException(ErrorCode.INVALID_REQUEST);
            candidate.setContent(request.getCandidateAnswer()); candidate.setDeliveryStatus("PENDING"); messageRepository.save(candidate);
            session.setPendingTurnId(turnId); session.setPendingTurnAt(Instant.now()); sessionRepository.save(session);
            int remaining = Math.max(0, (int) java.time.Duration.between(Instant.now(), session.deadline()).getSeconds());
            String phase = Boolean.TRUE.equals(session.getLastQuestionAsked()) ? "wrap_up" : remaining <= 180 ? "last_question" : "normal";
            var payload = InterviewTurnAiRequest.builder().sessionId(sessionId.toString()).language(session.getLanguage())
                    .persona(session.getPersona().getCode().toLowerCase(Locale.ROOT)).targetRole(session.getTargetRole())
                    .seniorityLevel(session.getSeniorityLevel().name().toLowerCase(Locale.ROOT)).candidateAnswer(request.getCandidateAnswer())
                    .jobDescription(session.getJobDescription()).contextDocuments(session.getCvMarkdown() == null ? List.of() : List.of(session.getCvMarkdown()))
                    .phase(phase).remainingSeconds(remaining).history(history.stream().filter(m -> !turnId.equals(m.getClientTurnId()) && m.getContent() != null && !m.getContent().isBlank())
                            .map(m -> TurnMessageDto.builder().sender(m.getSender().name().toLowerCase(Locale.ROOT)).content(m.getContent()).build()).toList()).build();
            return new Reservation(payload, null);
        });
    }

    private SessionMessageResponse completeTrial(UUID sessionId, UUID turnId, UUID guestId, String reply, String phase) {
        if (reply == null || reply.isBlank()) throw new AppException(ErrorCode.AI_UNAVAILABLE);
        return transactions.execute(status -> {
            var session = guestLocked(sessionId, guestId);
            if (!turnId.equals(session.getPendingTurnId())) throw new AppException(ErrorCode.INTERVIEW_BUSY);
            var candidate = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER).orElseThrow();
            candidate.setDeliveryStatus("COMPLETE"); messageRepository.save(candidate);
            var response = messageRepository.save(SessionMessage.builder().session(session).sender(MessageSender.PERSONA).clientTurnId(turnId)
                    .turnIndex(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId).stream().mapToInt(SessionMessage::getTurnIndex).max().orElse(-1) + 1)
                    .content(reply.trim()).phase(phase).build());
            session.setPendingTurnId(null); session.setPendingTurnAt(null); if ("last_question".equals(phase)) session.setLastQuestionAsked(true);
            sessionRepository.save(session); return message(response);
        });
    }

    public SessionMessageResponse submitTrialTurn(UUID sessionId, SubmitTurnRequest request, UUID guestId) {
        var reservation = reserveTrial(sessionId, request, guestId);
        if (reservation.cached() != null) return reservation.cached();
        try {
            var response = aiFeignClient.processInterviewTurn(reservation.payload());
            if (response == null || !"success".equals(response.getStatus())) throw new AppException(ErrorCode.AI_UNAVAILABLE);
            return completeTrial(sessionId, request.getClientTurnId(), guestId, response.getInterviewerReply(), reservation.payload().getPhase());
        } catch (RuntimeException error) {
            transactions.executeWithoutResult(status -> {
                guestLocked(sessionId, guestId);
                messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, request.getClientTurnId(), MessageSender.USER)
                        .ifPresent(message -> { message.setDeliveryStatus("UNKNOWN"); messageRepository.save(message); });
            });
            throw new AppException(ErrorCode.AI_UNAVAILABLE);
        }
    }

    private SessionMessageResponse complete(UUID sessionId, UUID turnId, Long owner, String reply, String phase) {
        if (reply == null || reply.isBlank()) throw new AppException(ErrorCode.AI_UNAVAILABLE);
        return transactions.execute(status -> {
            var session = locked(sessionId, owner);
            if (!turnId.equals(session.getPendingTurnId())) throw new AppException(ErrorCode.INTERVIEW_BUSY);
            var candidate = messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER).orElseThrow();
            candidate.setDeliveryStatus("COMPLETE");
            messageRepository.save(candidate);
            var replyMessage = messageRepository.save(SessionMessage.builder().session(session).sender(MessageSender.PERSONA)
                    .clientTurnId(turnId).turnIndex(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId).stream()
                            .mapToInt(SessionMessage::getTurnIndex).max().orElse(-1) + 1).content(reply.trim()).phase(phase).build());
            session.setPendingTurnId(null);
            session.setPendingTurnAt(null);
            if ("last_question".equals(phase)) session.setLastQuestionAsked(true);
            sessionRepository.save(session);
            return message(replyMessage);
        });
    }

    public void cancelTurn(UUID sessionId, UUID turnId, Long owner) {
        transactions.executeWithoutResult(status -> {
            var session = locked(sessionId, owner);
            if (!turnId.equals(session.getPendingTurnId())) {
                if (messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER).isEmpty()) {
                    // A cancellation can arrive while the stream task is still queued.
                    messageRepository.save(SessionMessage.builder().session(session).sender(MessageSender.USER)
                            .clientTurnId(turnId).content("").deliveryStatus("CANCELLED")
                            .turnIndex(messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId).size()).build());
                }
                return;
            }
            session.setPendingTurnId(null);
            session.setPendingTurnAt(null);
            sessionRepository.save(session);
            messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(sessionId, turnId, MessageSender.USER).ifPresent(m -> {
                m.setDeliveryStatus("INTERRUPTED");
                messageRepository.save(m);
            });
        });
    }

    public SessionMessageResponse streamTurn(UUID sessionId, SubmitTurnRequest request, Long owner, Consumer<JsonNode> onEvent) {
        var reservation = reserve(sessionId, request, owner);
        if (reservation.cached() != null) return reservation.cached();
        try {
            String reply = streams.stream(reservation.payload(), onEvent);
            return complete(sessionId, request.getClientTurnId(), owner, reply, reservation.payload().getPhase());
        } catch (RuntimeException error) {
            cancelTurn(sessionId, request.getClientTurnId(), owner);
            throw error;
        }
    }

    public SessionMessageResponse submitTurn(UUID sessionId, SubmitTurnRequest request) {
        Long owner = currentUser.requireId();
        var reservation = reserve(sessionId, request, owner);
        if (reservation.cached() != null) return reservation.cached();
        try {
            var response = aiFeignClient.processInterviewTurn(reservation.payload());
            if (response == null || !"success".equals(response.getStatus())) throw new AppException(ErrorCode.AI_UNAVAILABLE);
            return complete(sessionId, request.getClientTurnId(), owner, response.getInterviewerReply(), reservation.payload().getPhase());
        } catch (RuntimeException error) {
            cancelTurn(sessionId, request.getClientTurnId(), owner);
            throw new AppException(ErrorCode.AI_UNAVAILABLE);
        }
    }

    @Transactional
    public InterviewFeedbackResponse finishSession(UUID sessionId) {
        return finishSession(sessionId, null);
    }

    @Transactional
    public InterviewFeedbackResponse finishSession(UUID sessionId, String integrityReportJson) {
        return finishSessionInternal(sessionId, integrityReportJson, currentUser.requireId(), null);
    }

    @Transactional
    public InterviewFeedbackResponse finishTrialSession(UUID sessionId, UUID guestId) {
        return finishSessionInternal(sessionId, null, null, guestId);
    }

    private InterviewFeedbackResponse finishSessionInternal(UUID sessionId, String integrityReportJson, Long userId, UUID guestId) {
        Instant finishedAt = Instant.now();
        var session = guestId == null ? locked(sessionId, userId) : guestLocked(sessionId, guestId);
        if (session.getStatus() == SessionStatus.ABANDONED) throw new AppException(ErrorCode.INTERVIEW_CLOSED);
        if (session.getPendingTurnId() != null) throw new AppException(ErrorCode.INTERVIEW_BUSY);
        var previous = feedbackRepository.findBySessionId(sessionId);
        if (previous.isPresent()) return mapToFeedbackResponse(previous.get());
        if (guestId != null && !finishedAt.isBefore(session.deadline())) {
            log.info("Trial interview time limit reached: sessionId={}, deadline={}, action=finalize_feedback", sessionId, session.deadline());
        }
        var history = messageRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);
        if (history.stream().noneMatch(m -> m.getSender() == MessageSender.USER && m.getContent().trim().length() >= 5)) {
            throw new AppException(ErrorCode.INSUFFICIENT_INTERVIEW_DATA);
        }
        InterviewFinalizeAiResponse response;
        try {
            response = aiFeignClient.finalizeInterviewFeedback(InterviewFinalizeAiRequest.builder()
                    .persona(session.getPersona().getCode().toLowerCase(Locale.ROOT)).targetRole(session.getTargetRole())
                    .seniorityLevel(session.getSeniorityLevel().name().toLowerCase(Locale.ROOT)).language(session.getLanguage())
                    .history(history.stream().filter(m -> m.getContent() != null && !m.getContent().isBlank()).map(m -> TurnMessageDto.builder()
                            .sender(m.getSender().name().toLowerCase(Locale.ROOT)).content(m.getContent()).build()).toList()).build());
        } catch (Exception error) { throw new AppException(ErrorCode.AI_UNAVAILABLE); }
        if (response == null || !"success".equals(response.getStatus()) || response.getData() == null
                || response.getData().getOverallScore() == null) throw new AppException(ErrorCode.AI_UNAVAILABLE);
        var data = response.getData();
        if (java.util.stream.Stream.of(data.getOverallScore(), data.getTechnicalScore(), data.getCommunicationScore(),
                data.getProblemSolvingScore(), data.getSystemDesignScore(), data.getConfidenceScore(), data.getCultureFitScore())
                .anyMatch(score -> score == null || score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new AppException(ErrorCode.AI_UNAVAILABLE);
        }
        String rubrics;
        try { rubrics = JSON.writeValueAsString(data.getRubrics()); }
        catch (Exception error) { throw new AppException(ErrorCode.AI_UNAVAILABLE); }
        BigDecimal finalScore = data.getOverallScore();
        if (Boolean.TRUE.equals(session.getStrictMode()) && integrityReportJson != null) {
            try {
                JsonNode parsed = JSON.readTree(integrityReportJson);
                if (parsed instanceof ObjectNode report && report.path("monitoring_available").asBoolean(false)
                        && report.path("final_integrity_score").isNumber()) {
                    double integrity = report.path("final_integrity_score").asDouble();
                    if (Double.isFinite(integrity) && integrity >= 0 && integrity <= 100) {
                        BigDecimal deduction = BigDecimal.valueOf(100).subtract(BigDecimal.valueOf(integrity));
                        finalScore = data.getOverallScore().subtract(deduction).max(BigDecimal.ZERO);
                        ObjectNode scoring = report.putObject("score_breakdown");
                        scoring.put("content_score", data.getOverallScore());
                        scoring.put("camera_deduction", data.getOverallScore().subtract(finalScore));
                        scoring.put("final_score", finalScore);
                        integrityReportJson = JSON.writeValueAsString(report);
                    }
                }
            } catch (Exception ignored) { /* Invalid monitoring data is reported as unavailable, never as a deduction. */ }
        }
        String finalRating = finalScore.compareTo(BigDecimal.valueOf(80)) >= 0 ? "GIỎI"
                : finalScore.compareTo(BigDecimal.valueOf(60)) >= 0 ? "KHÁ" : "YẾU";
        var feedback = feedbackRepository.save(SessionFeedback.builder().session(session).integrityReportJson(integrityReportJson)
                .overallScore(finalScore).overallRating(finalRating)
                .technicalScore(data.getTechnicalScore()).communicationScore(data.getCommunicationScore())
                .problemSolvingScore(data.getProblemSolvingScore()).systemDesignScore(data.getSystemDesignScore())
                .confidenceScore(data.getConfidenceScore()).cultureFitScore(data.getCultureFitScore())
                .strengths(join(data.getStrengths())).weaknesses(join(data.getWeaknesses()))
                .recommendations(join(data.getRecommendations())).summaryComment(data.getSummaryComment()).rubricsJson(rubrics).build());
        session.setStatus(SessionStatus.COMPLETED);
        session.setEndedAt(finishedAt);
        sessionRepository.save(session);
        return mapToFeedbackResponse(feedback);
    }

    private String join(List<String> values) { return values == null ? "" : String.join("\n", values); }

    @Transactional
    public void abandonSession(UUID id) {
        var session = locked(id, currentUser.requireId());
        if (session.getPendingTurnId() != null) throw new AppException(ErrorCode.INTERVIEW_BUSY);
        if (session.getStatus() == SessionStatus.IN_PROGRESS) {
            session.setStatus(SessionStatus.ABANDONED);
            session.setEndedAt(Instant.now());
            sessionRepository.save(session);
        }
    }

    @Transactional
    public InterviewSessionDetailResponse getSessionDetail(UUID id) { return getSessionDetail(id, currentUser.requireId()); }

    @Transactional
    public InterviewSessionDetailResponse getSessionDetail(UUID id, Long owner) {
        var session = owned(id, owner);
        if (session.getPendingTurnId() != null && (session.getPendingTurnAt() == null
                || !session.getPendingTurnAt().isAfter(Instant.now().minusSeconds(330)))) {
            cancelTurn(id, session.getPendingTurnId(), owner);
        }
        return detail(session);
    }

    @Transactional(readOnly = true)
    public List<InterviewSessionDetailResponse> getHistory() {
        return sessionRepository.findByUserIdOrderByStartedAtDesc(currentUser.requireId()).stream().map(this::detail).toList();
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<InterviewAttemptResponse> getAttempts(int page, int size) {
        if (page < 0 || size < 1 || size > 48) throw new AppException(ErrorCode.INVALID_REQUEST);
        return sessionRepository.findAttempts(currentUser.requireId(), org.springframework.data.domain.PageRequest.of(page, size));
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<InterviewAttemptGroupResponse> getAttemptGroups(int page, int size) {
        if (page < 0 || size < 1 || size > 48) throw new AppException(ErrorCode.INVALID_REQUEST);
        // Resolve ancestry before pagination, using only this owner's lightweight summaries.
        // Messages, CV/JD and feedback details are not loaded for the history list.
        var attempts = sessionRepository.findAttempts(currentUser.requireId(), org.springframework.data.domain.Pageable.unpaged()).getContent();
        Map<UUID, InterviewAttemptResponse> byId = new HashMap<>();
        attempts.forEach(attempt -> byId.put(attempt.sessionId(), attempt));
        Map<UUID, UUID> roots = new HashMap<>();
        Map<UUID, List<InterviewAttemptResponse>> groups = new LinkedHashMap<>();
        for (var attempt : attempts) {
            UUID root = historyRoot(attempt.sessionId(), byId, roots);
            groups.computeIfAbsent(root, ignored -> new ArrayList<>()).add(attempt);
        }
        var chronological = Comparator.comparing(InterviewAttemptResponse::startedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(InterviewAttemptResponse::sessionId);
        var result = groups.entrySet().stream().map(entry -> {
            var members = entry.getValue();
            var retries = members.stream().filter(attempt -> !attempt.sessionId().equals(entry.getKey())).sorted(chronological).toList();
            Instant latest = members.stream().map(InterviewAttemptResponse::startedAt).filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
            return new InterviewAttemptGroupResponse(byId.get(entry.getKey()), retries, latest);
        }).toList();
        var pageable = org.springframework.data.domain.PageRequest.of(page, size);
        int from = (int) Math.min(pageable.getOffset(), result.size());
        int to = Math.min(from + size, result.size());
        return new org.springframework.data.domain.PageImpl<>(result.subList(from, to), pageable, result.size());
    }

    private UUID historyRoot(UUID id, Map<UUID, InterviewAttemptResponse> byId, Map<UUID, UUID> roots) {
        Set<UUID> visited = new LinkedHashSet<>();
        UUID cursor = id;
        while (!roots.containsKey(cursor)) {
            if (!visited.add(cursor)) {
                // Legacy corrupt cycles must not hang history or hide any owned attempt.
                UUID cycle = cursor;
                cursor = visited.stream().dropWhile(value -> !value.equals(cycle)).min(UUID::compareTo).orElse(cursor);
                break;
            }
            UUID parent = byId.get(cursor).retryOfSessionId();
            // Never fetch an absent/foreign ancestor just to complete a history group.
            if (parent == null || !byId.containsKey(parent)) break;
            cursor = parent;
        }
        UUID root = roots.getOrDefault(cursor, cursor);
        visited.forEach(value -> roots.put(value, root));
        return root;
    }

    @Transactional(readOnly = true)
    public InterviewFeedbackResponse getSessionFeedback(UUID id) {
        owned(id, currentUser.requireId());
        return mapToFeedbackResponse(feedbackRepository.findBySessionId(id)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_FEEDBACK_NOT_FOUND)));
    }

    @Transactional(readOnly = true)
    public InterviewFeedbackResponse getTrialSessionFeedback(UUID id, UUID guestId) {
        var session = sessionRepository.findByIdAndGuestId(id, guestId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_NOT_FOUND));
        return mapToFeedbackResponse(feedbackRepository.findBySessionId(session.getId())
                .orElseThrow(() -> new AppException(ErrorCode.INTERVIEW_FEEDBACK_NOT_FOUND)));
    }

    private InterviewSessionDetailResponse detail(InterviewSession session) {
        return InterviewSessionDetailResponse.builder().sessionId(session.getId()).userId(session.getUserId())
                .interviewMode(Objects.toString(session.getInterviewMode(), "chat"))
                .retryOfSessionId(session.getRetryOfSessionId())
                .personaCode(session.getPersona().getCode()).personaName(session.getPersona().getName())
                .targetRole(session.getTargetRole()).seniorityLevel(session.getSeniorityLevel()).status(session.getStatus())
                .durationMinutes(session.getDurationMinutes()).deadline(session.deadline()).language(session.getLanguage())
                .strictMode(session.getStrictMode()).lastQuestionAsked(session.getLastQuestionAsked())
                .jobDescription(session.getJobDescription()).pendingTurnId(session.getPendingTurnId())
                .startedAt(session.getStartedAt()).endedAt(session.getEndedAt())
                .messages(messageRepository.findBySessionIdOrderByTurnIndexAsc(session.getId()).stream().map(this::message).toList()).build();
    }

    private SessionMessageResponse message(SessionMessage m) {
        return SessionMessageResponse.builder().id(m.getId()).clientTurnId(m.getClientTurnId())
                .deliveryStatus(m.getDeliveryStatus()).phase(m.getPhase()).sender(m.getSender()).content(m.getContent())
                .turnIndex(m.getTurnIndex()).createdAt(m.getCreatedAt()).build();
    }

    private InterviewFeedbackResponse mapToFeedbackResponse(SessionFeedback f) {
        return InterviewFeedbackResponse.builder().feedbackId(f.getId()).sessionId(f.getSession().getId()).integrityReportJson(f.getIntegrityReportJson())
                .overallScore(f.getOverallScore()).overallRating(f.getOverallRating()).technicalScore(f.getTechnicalScore())
                .communicationScore(f.getCommunicationScore()).problemSolvingScore(f.getProblemSolvingScore())
                .systemDesignScore(f.getSystemDesignScore()).confidenceScore(f.getConfidenceScore()).cultureFitScore(f.getCultureFitScore())
                .rubricsJson(f.getRubricsJson()).strengths(f.getStrengths()).weaknesses(f.getWeaknesses())
                .recommendations(f.getRecommendations()).summaryComment(f.getSummaryComment()).createdAt(f.getCreatedAt()).build();
    }

    @Transactional(readOnly = true)
    public List<PersonaResponse> getAllPersonas() {
        return personaRepository.findAll().stream().map(p -> PersonaResponse.builder().code(p.getCode()).name(p.getName())
                .description(p.getDescription()).role(p.getRole()).difficulty(p.getDifficulty()).tags(list(p.getTags()))
                .focusAreas(list(p.getFocusAreas())).avatarUrl(p.getAvatarUrl()).build()).toList();
    }

    private List<String> list(String value) {
        if (value == null || value.isBlank()) return List.of();
        try { return JSON.readValue(value, new TypeReference<List<String>>() {}); }
        catch (Exception ignored) { return Arrays.stream(value.split(",")).map(String::trim).toList(); }
    }

    public CvParseAiResponse parseCv(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) throw new AppException(ErrorCode.INVALID_REQUEST);
        CvParseAiResponse result;
        try {
            result = aiFeignClient.parseCv(file);
        } catch (Exception error) {
            log.warn("Interview CV parsing request failed: upstreamStatus={}, exception={}, cause={}, bytes={}",
                    error instanceof feign.FeignException upstream ? upstream.status() : null,
                    error.getClass().getSimpleName(), error.getCause() == null ? "none" : error.getCause().getClass().getSimpleName(), file.getSize());
            throw new AppException(ErrorCode.AI_UNAVAILABLE);
        }
        if (result != null && "error".equalsIgnoreCase(result.getStatus())) {
            log.info("Interview CV parser rejected document: status=error, bytes={}", file.getSize());
            String message = result.getMessage();
            if (message == null || message.isBlank() || "CV cannot be parsed".equals(message)) {
                message = "Không đọc được nội dung CV. Vui lòng dùng PDF có thể chọn/sao chép chữ hoặc file DOCX hợp lệ.";
            }
            return CvParseAiResponse.builder().status("error").message(message).build();
        }
        if (result == null || !result.isSuccess()) {
            log.warn("Interview CV parser returned an invalid response: status={}, hasText={}",
                    result == null ? "missing" : result.getStatus(), result != null && result.getMarkdownText() != null && !result.getMarkdownText().isBlank());
            throw new AppException(ErrorCode.AI_UNAVAILABLE);
        }
        return result;
    }
}
