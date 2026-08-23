package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.common.dto.request.codeexecution.SubmissionRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.domain.codeexecution.service.SubmissionService;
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

    /**
     * POST /api/submissions — Submit code for execution.
     * Returns submissionId immediately (in Phase 4, execution is async).
     */
    @PostMapping
    public ResponseEntity<ApiResponse<SubmissionResponse>> createSubmission(
            @Valid @RequestBody SubmissionRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {

        // Extract userId from authenticated user (null if anonymous)
        Long userId = null;
        if (authentication != null && authentication.isAuthenticated()) {
            // Assuming the principal name is the user ID or can be resolved
            try {
                userId = Long.parseLong(authentication.getName());
            } catch (NumberFormatException e) {
                // Principal is not a numeric ID — could be username/email
                userId = null;
            }
        }

        String clientIp = getClientIp(httpRequest);

        SubmissionResponse response = submissionService.createSubmission(request, userId, clientIp);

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
    public ResponseEntity<ApiResponse<SubmissionResponse>> getSubmission(@PathVariable String id) {
        SubmissionResponse response = submissionService.getSubmission(id);

        return ResponseEntity.ok(
                ApiResponse.<SubmissionResponse>builder()
                        .message("Submission retrieved successfully")
                        .result(response)
                        .build()
        );
    }

    /**
     * Extract real client IP, respecting X-Forwarded-For header for proxied requests.
     */
    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
