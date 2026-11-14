package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.common.dto.request.codeexecution.SubmissionRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.codeexecution.service.SubmissionService;
import com.luyenladau.config.CodeExecutionQuota;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/submissions")
@RequiredArgsConstructor
public class SubmissionController {

    private final SubmissionService submissionService;
    private final CodeExecutionQuota codeExecutionQuota;
    private final UserRepository userRepository;

    /**
     * POST /api/submissions — Submit code for execution.
     * Returns submissionId immediately (in Phase 4, execution is async).
     */
    @PostMapping
    public ResponseEntity<ApiResponse<SubmissionResponse>> createSubmission(
            @Valid @RequestBody SubmissionRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {

        // Extract userId from authenticated user (email → lookup)
        Long userId = null;
        if (authentication != null && authentication.isAuthenticated()) {
            String email = authentication.getName();
            userId = userRepository.findByEmail(email)
                    .map(user -> user.getId())
                    .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        }

        String clientIp = getClientIp(httpRequest);

        SubmissionResponse response;
        try (var permit = codeExecutionQuota.acquire(userId)) {
            response = submissionService.createSubmission(request, userId, clientIp);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<SubmissionResponse>builder()
                        .message("Submission created successfully")
                        .result(response)
                        .build()
        );
    }

    /**
     * GET /api/submissions/{id} — Get submission details and results (poll fallback).
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getSubmission(
            @PathVariable String id, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        Long userId = userRepository.findByEmail(authentication.getName())
                .map(user -> user.getId())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        SubmissionResponse response = submissionService.getSubmission(id, userId);

        return ResponseEntity.ok(
                ApiResponse.<SubmissionResponse>builder()
                        .message("Submission retrieved successfully")
                        .result(response)
                        .build()
        );
    }

    /**
     * The servlet container resolves forwarded addresses only for trusted proxies.
     */
    private String getClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
