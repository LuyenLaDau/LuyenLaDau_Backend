package com.luyenladau.domain.trial.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.domain.trial.service.TrialGuestService;
import com.luyenladau.domain.evaluation.service.EvaluationService;
import com.luyenladau.domain.evaluation.dto.CvEvaluationResponse;
import com.luyenladau.domain.interview.service.InterviewService;
import com.luyenladau.common.dto.request.interview.StartInterviewSessionRequest;
import com.luyenladau.common.dto.resposne.interview.InterviewSessionDetailResponse;
import com.luyenladau.common.dto.request.interview.SubmitTurnRequest;
import com.luyenladau.common.dto.resposne.interview.SessionMessageResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewFeedbackResponse;
import com.luyenladau.common.dto.resposne.ai.CvParseAiResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/trials")
@RequiredArgsConstructor
public class TrialController {
    private final TrialGuestService guests;
    private final EvaluationService evaluations;
    private final InterviewService interviews;
    @Value("${app.cors.allowed-origins}") private String allowedOrigins;
    @Value("${app.trials.cookie-secure:${app.auth.refresh-cookie-secure:false}}") private boolean secureCookie;

    @PostMapping("/guest")
    public ApiResponse<Map<String, String>> bootstrap(HttpServletRequest request, HttpServletResponse response,
            @RequestParam(defaultValue = "false") boolean newAttempt) {
        String origin = request.getHeader("Origin");
        if (origin == null || Arrays.stream(allowedOrigins.split(",")).map(String::trim).noneMatch(origin::equals))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        var existing = request.getCookies() == null ? null : Arrays.stream(request.getCookies())
                .filter(cookie -> TrialGuestService.COOKIE_NAME.equals(cookie.getName())).findFirst().orElse(null);
        String token;
        try { token = existing == null ? null : existing.getValue(); if (token != null) guests.requireGuest(token); }
        catch (RuntimeException invalid) { token = null; }
        // Explicit setup requests may start a fresh test; room/result reloads keep their identity.
        if (guests.isTestMode() && newAttempt) token = null;
        if (token == null) token = guests.issue(request.getRemoteAddr());
        var cookie = new Cookie(TrialGuestService.COOKIE_NAME, token);
        cookie.setHttpOnly(true); cookie.setSecure(secureCookie); cookie.setPath("/trials");
        cookie.setMaxAge((int) TrialGuestService.COOKIE_TTL_SECONDS); cookie.setAttribute("SameSite", "Lax");
        response.addCookie(cookie);
        return ApiResponse.<Map<String, String>>builder().result(Map.of("status", "ready")).build();
    }

    @GetMapping("/status")
    public ApiResponse<TrialGuestService.Status> status(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie) {
        return ApiResponse.<TrialGuestService.Status>builder().result(guests.status(guests.requireGuest(cookie))).build();
    }

    @PostMapping(value = "/cv/rate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CvEvaluationResponse> rateCv(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "target_role", defaultValue = "Software Engineer") String role,
            @RequestParam(value = "job_description", required = false) String description,
            @RequestParam("request_id") java.util.UUID requestId, HttpServletRequest request) {
        requireAllowedOrigin(request);
        UUID guestId = guests.requireGuest(cookie);
        guests.admitCv(request.getRemoteAddr());
        return ApiResponse.<CvEvaluationResponse>builder()
                .result(evaluations.rateCvTrial(file, role, description, guestId, requestId)).build();
    }

    @GetMapping("/cv/{id}")
    public ApiResponse<CvEvaluationResponse> cvResult(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
                                                       @PathVariable UUID id) {
        return ApiResponse.<CvEvaluationResponse>builder().result(evaluations.getCvEvaluationDetail(id, guests.requireGuest(cookie))).build();
    }

    @GetMapping("/cv/{id}/document")
    public ResponseEntity<byte[]> cvDocument(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
                                              @PathVariable UUID id) {
        var document = evaluations.getTrialDocument(id, guests.requireGuest(cookie));
        var type = document.getFileName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") ? MediaType.APPLICATION_PDF
                : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        return ResponseEntity.ok().contentType(type).header("Cache-Control", "private, no-store")
                .body(document.getFileContent());
    }

    @PostMapping("/cv/{id}/storage")
    public ApiResponse<Map<String, Boolean>> storeCv(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @PathVariable UUID id, HttpServletRequest request) {
        requireAllowedOrigin(request);
        UUID guestId = guests.requireGuest(cookie);
        guests.admitStorage(guestId, request.getRemoteAddr());
        // Validate ownership before attempting storage, including when Cloudinary is unavailable.
        evaluations.getTrialDocument(id, guestId);
        try {
            return ApiResponse.<Map<String, Boolean>>builder().result(Map.of("stored", evaluations.storeTrialCv(id, guestId))).build();
        } catch (RuntimeException unavailable) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Chưa thể lưu CV lên đám mây. Kết quả đánh giá vẫn được giữ lại.");
        }
    }

    @PostMapping("/interviews/start")
    public ApiResponse<InterviewSessionDetailResponse> startInterview(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @Valid @RequestBody StartInterviewSessionRequest payload, HttpServletRequest request) {
        requireAllowedOrigin(request);
        UUID guestId = guests.requireGuest(cookie);
        guests.admitInterview(request.getRemoteAddr());
        return ApiResponse.<InterviewSessionDetailResponse>builder().result(interviews.startTrialSession(payload, guestId)).build();
    }

    @PostMapping(value = "/interviews/parse-cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CvParseAiResponse> parseTrialCv(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @RequestPart("file") MultipartFile file, HttpServletRequest request) {
        requireAllowedOrigin(request);
        UUID guestId = guests.requireGuest(cookie); guests.admitParse(guestId, request.getRemoteAddr());
        return ApiResponse.<CvParseAiResponse>builder().result(interviews.parseCv(file)).build();
    }

    @GetMapping("/interviews/{sessionId}")
    public ApiResponse<InterviewSessionDetailResponse> trialInterview(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @PathVariable UUID sessionId) {
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(interviews.getTrialSessionDetail(sessionId, guests.requireGuest(cookie))).build();
    }

    @PostMapping("/interviews/{sessionId}/turns")
    public ApiResponse<SessionMessageResponse> trialTurn(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @PathVariable UUID sessionId, @Valid @RequestBody SubmitTurnRequest payload, HttpServletRequest request) {
        requireAllowedOrigin(request);
        UUID guestId = guests.requireGuest(cookie); guests.admitInterviewTurn(request.getRemoteAddr());
        return ApiResponse.<SessionMessageResponse>builder().result(interviews.submitTrialTurn(sessionId, payload, guestId)).build();
    }

    @PostMapping("/interviews/{sessionId}/finish")
    public ApiResponse<InterviewFeedbackResponse> finishTrialInterview(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @PathVariable UUID sessionId, HttpServletRequest request) {
        requireAllowedOrigin(request);
        return ApiResponse.<InterviewFeedbackResponse>builder().result(interviews.finishTrialSession(sessionId, guests.requireGuest(cookie))).build();
    }

    @GetMapping("/interviews/{sessionId}/feedback")
    public ApiResponse<InterviewFeedbackResponse> trialFeedback(@CookieValue(name = TrialGuestService.COOKIE_NAME, required = false) String cookie,
            @PathVariable UUID sessionId) {
        return ApiResponse.<InterviewFeedbackResponse>builder().result(interviews.getTrialSessionFeedback(sessionId, guests.requireGuest(cookie))).build();
    }

    private void requireAllowedOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null || Arrays.stream(allowedOrigins.split(",")).map(String::trim).noneMatch(origin::equals))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
    }
}
