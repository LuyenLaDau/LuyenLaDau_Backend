package com.luyenladau.domain.interview.controller;

import com.luyenladau.common.dto.request.interview.StartInterviewSessionRequest;
import com.luyenladau.common.dto.request.interview.SubmitTurnRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewFeedbackResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewSessionDetailResponse;
import com.luyenladau.common.dto.resposne.interview.PersonaResponse;
import com.luyenladau.common.dto.resposne.interview.SessionMessageResponse;
import com.luyenladau.domain.interview.service.InterviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.luyenladau.common.dto.resposne.ai.CvParseAiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/interviews", "/api/interviews"})
public class InterviewController {

    private final InterviewService interviewService;
    private final com.luyenladau.domain.auth.service.CurrentUserService currentUser;
    private final com.luyenladau.integration.ai.client.AiAccessService access;
    private final com.luyenladau.config.InterviewExecutor executor;
    private final org.springframework.web.client.RestClient aiRestClient;

    public record RetryRequest(@jakarta.validation.constraints.NotNull UUID startRequestId) {}

    @GetMapping("/attempts")
    public ApiResponse<org.springframework.data.domain.Page<com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse>> attempts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return ApiResponse.<org.springframework.data.domain.Page<com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse>>builder()
                .result(interviewService.getAttempts(page, size)).build();
    }

    @GetMapping("/attempt-groups")
    public ApiResponse<org.springframework.data.domain.Page<com.luyenladau.common.dto.resposne.interview.InterviewAttemptGroupResponse>> attemptGroups(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return ApiResponse.<org.springframework.data.domain.Page<com.luyenladau.common.dto.resposne.interview.InterviewAttemptGroupResponse>>builder()
                .result(interviewService.getAttemptGroups(page, size)).build();
    }

    @PostMapping("/{sessionId}/retry")
    public ApiResponse<InterviewSessionDetailResponse> retry(@PathVariable UUID sessionId, @Valid @RequestBody RetryRequest request) {
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(interviewService.retrySession(sessionId, request.startRequestId())).build();
    }

    @GetMapping("/history")
    public ApiResponse<List<InterviewSessionDetailResponse>> history() {
        return ApiResponse.<List<InterviewSessionDetailResponse>>builder().result(interviewService.getHistory()).build();
    }

    @GetMapping("/ai-access")
    public ApiResponse<java.util.Map<String, String>> previewAccess() {
        Long owner = currentUser.requireId();
        return ApiResponse.<java.util.Map<String, String>>builder()
                .result(access.ticket(owner, "preview-" + owner, "preview", java.time.Instant.now().plusSeconds(300))).build();
    }

    @GetMapping("/{sessionId}/ai-access")
    public ApiResponse<java.util.Map<String, String>> sessionAccess(@PathVariable UUID sessionId) {
        var session = interviewService.getSessionDetail(sessionId);
        return ApiResponse.<java.util.Map<String, String>>builder()
                .result(access.ticket(session.getUserId(), sessionId.toString(), "interview", session.getDeadline().plusSeconds(300), session.getStartedAt())).build();
    }

    @GetMapping("/{sessionId}/audit-report")
    public ApiResponse<com.fasterxml.jackson.databind.JsonNode> audit(@PathVariable UUID sessionId) {
        var session = interviewService.getSessionDetail(sessionId);
        if (!Boolean.TRUE.equals(session.getStrictMode())) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST);
        }
        var report = aiRestClient.get().uri("/proctor/audit-report?session_id=" + sessionId).retrieve()
                .body(com.fasterxml.jackson.databind.JsonNode.class);
        return ApiResponse.<com.fasterxml.jackson.databind.JsonNode>builder().result(report).build();
    }

    @PostMapping(value = "/{sessionId}/turns/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter streamTurn(
            @PathVariable UUID sessionId, @Valid @RequestBody SubmitTurnRequest request) {
        Long owner = currentUser.requireId();
        interviewService.getSessionDetail(sessionId, owner); // Return 404 before opening a foreign stream.
        var emitter = new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(330000L);
        emitter.onTimeout(() -> interviewService.cancelTurn(sessionId, request.getClientTurnId(), owner));
        emitter.onCompletion(() -> interviewService.cancelTurn(sessionId, request.getClientTurnId(), owner));
        try { executor.execute(() -> {
            try {
                var reply = interviewService.streamTurn(sessionId, request, owner, event -> {
                    try { emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event().data(event)); }
                    catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
                });
                emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event().data(
                        java.util.Map.of("type", "done", "full_text", reply.getContent(), "phase", reply.getPhase(),
                                "message_id", reply.getId(), "session_id", sessionId)));
                emitter.complete();
            } catch (Exception error) {
                try {
                    emitter.send(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.event().data(
                            java.util.Map.of("type", "error", "message", "Không thể hoàn tất lượt phỏng vấn. Câu trả lời đã gửi được giữ lại; vui lòng thử lại.")));
                    emitter.complete();
                } catch (java.io.IOException ignored) { emitter.completeWithError(error); }
            }
        }); } catch (java.util.concurrent.RejectedExecutionException busy) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE);
        }
        return emitter;
    }

    @PostMapping("/{sessionId}/turns/{turnId}/cancel")
    public ApiResponse<Void> cancelTurn(@PathVariable UUID sessionId, @PathVariable UUID turnId) {
        interviewService.cancelTurn(sessionId, turnId, currentUser.requireId());
        return ApiResponse.<Void>builder().build();
    }

    @GetMapping("/personas")
    public ApiResponse<List<PersonaResponse>> getAllPersonas() {
        List<PersonaResponse> response = interviewService.getAllPersonas();
        return ApiResponse.<List<PersonaResponse>>builder()
                .result(response)
                .build();
    }

    @PostMapping(value = "/parse-cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CvParseAiResponse> parseCv(@RequestPart("file") MultipartFile file) {
        CvParseAiResponse response = interviewService.parseCv(file);
        return ApiResponse.<CvParseAiResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/start")
    public ApiResponse<InterviewSessionDetailResponse> startSession(@Valid @RequestBody StartInterviewSessionRequest request) {
        InterviewSessionDetailResponse response = interviewService.startSession(request);
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/{sessionId}/turns")
    public ApiResponse<SessionMessageResponse> submitTurn(
            @PathVariable UUID sessionId,
            @Valid @RequestBody SubmitTurnRequest request) {
        SessionMessageResponse response = interviewService.submitTurn(sessionId, request);
        return ApiResponse.<SessionMessageResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/{sessionId}/finish")
    public ApiResponse<InterviewFeedbackResponse> finishSession(@PathVariable UUID sessionId) {
        var detail = interviewService.getSessionDetail(sessionId);
        if (detail.getStatus() == com.luyenladau.domain.interview.enums.SessionStatus.COMPLETED) {
            return ApiResponse.<InterviewFeedbackResponse>builder().result(interviewService.getSessionFeedback(sessionId)).build();
        }
        String report = null;
        if (Boolean.TRUE.equals(detail.getStrictMode())) {
            try {
                report = aiRestClient.get().uri("/proctor/audit-report?session_id=" + sessionId).retrieve().body(String.class);
            } catch (org.springframework.web.client.RestClientException unavailable) {
                report = "{\"monitoring_available\":false,\"monitoring_complete\":false}";
            }
        }
        InterviewFeedbackResponse response = interviewService.finishSession(sessionId, report);
        try { aiRestClient.delete().uri("/mock-interview/memory/" + sessionId).retrieve().toBodilessEntity(); }
        catch (org.springframework.web.client.RestClientException ignored) { /* TTL also expires memory if AI is temporarily unavailable. */ }
        return ApiResponse.<InterviewFeedbackResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/{sessionId}/abandon")
    public ApiResponse<Void> abandon(@PathVariable UUID sessionId) {
        interviewService.abandonSession(sessionId);
        try { aiRestClient.delete().uri("/mock-interview/memory/" + sessionId).retrieve().toBodilessEntity(); }
        catch (org.springframework.web.client.RestClientException ignored) { /* Memory also has a TTL. */ }
        return ApiResponse.<Void>builder().build();
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<InterviewSessionDetailResponse> getSessionDetail(@PathVariable UUID sessionId) {
        InterviewSessionDetailResponse response = interviewService.getSessionDetail(sessionId);
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(response)
                .build();
    }

    @GetMapping("/{sessionId}/feedback")
    public ApiResponse<InterviewFeedbackResponse> getSessionFeedback(@PathVariable UUID sessionId) {
        InterviewFeedbackResponse response = interviewService.getSessionFeedback(sessionId);
        return ApiResponse.<InterviewFeedbackResponse>builder()
                .result(response)
                .build();
    }
}
