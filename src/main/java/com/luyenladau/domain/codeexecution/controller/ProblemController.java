package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.common.dto.request.codeexecution.RunCodeRequest;
import com.luyenladau.common.dto.request.codeexecution.SubmitCodeRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.codeexecution.ProblemResponse;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.codeexecution.service.JudgeService;
import com.luyenladau.domain.codeexecution.service.ProblemService;
import com.luyenladau.config.CodeExecutionQuota;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/problems")
@RequiredArgsConstructor
public class ProblemController {

    private final ProblemService problemService;
    private final JudgeService judgeService;
    private final CodeExecutionQuota codeExecutionQuota;
    private final UserRepository userRepository;

    /**
     * GET /api/problems — List all problems (paginated, filterable).
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Page<ProblemResponse>>> listProblems(
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        if (page < 0 || size < 1) throw new AppException(ErrorCode.INVALID_REQUEST);
        Pageable pageable = PageRequest.of(page, Math.min(size, 50), Sort.by("id").ascending());
        Page<ProblemResponse> problems = problemService.listProblems(difficulty, category, search, pageable);

        return ResponseEntity.ok(
                ApiResponse.<Page<ProblemResponse>>builder()
                        .message("Problems retrieved successfully")
                        .result(problems)
                        .build()
        );
    }

    /**
     * GET /api/problems/{id} — Get problem detail with visible test cases.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProblemResponse>> getProblem(@PathVariable Long id, Authentication authentication) {
        Long viewerId = authentication == null || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                ? null : extractUserId(authentication);
        ProblemResponse problem = problemService.getProblemDetail(id, viewerId);

        return ResponseEntity.ok(
                ApiResponse.<ProblemResponse>builder()
                        .message("Problem retrieved successfully")
                        .result(problem)
                        .build()
        );
    }

    /**
     * POST /api/problems/{id}/run — Run code with custom input (sandbox).
     * Does NOT judge against test cases.
     */
    @PostMapping("/{id}/run")
    public ResponseEntity<ApiResponse<SubmissionResponse>> runCode(
            @PathVariable Long id,
            @Valid @RequestBody RunCodeRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {

        request.setProblemId(id);
        Long userId = extractUserId(authentication);
        String clientIp = getClientIp(httpRequest);

        SubmissionResponse response;
        try (var permit = codeExecutionQuota.acquire(userId)) {
            response = judgeService.runCode(request, userId, clientIp);
        }

        return ResponseEntity.ok(
                ApiResponse.<SubmissionResponse>builder()
                        .message("Code executed successfully")
                        .result(response)
                        .build()
        );
    }

    /**
     * POST /api/problems/{id}/submit — Submit code for judging against ALL test cases.
     * Returns verdict + per-test results.
     */
    @PostMapping("/{id}/submit")
    public ResponseEntity<ApiResponse<SubmissionResponse>> submitCode(
            @PathVariable Long id,
            @Valid @RequestBody SubmitCodeRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {

        request.setProblemId(id);
        Long userId = extractUserId(authentication);
        String clientIp = getClientIp(httpRequest);

        SubmissionResponse response;
        try (var permit = codeExecutionQuota.acquire(userId)) {
            response = judgeService.submitCode(request, userId, clientIp);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<SubmissionResponse>builder()
                        .message("Submission judged successfully")
                        .result(response)
                        .build()
        );
    }

    /**
     * GET /api/problems/{id}/submissions — Get user's submission history for a problem.
     */
    @GetMapping("/{id}/submissions")
    public ResponseEntity<ApiResponse<List<SubmissionResponse>>> getSubmissions(
            @PathVariable Long id,
            Authentication authentication) {

        Long userId = extractUserId(authentication);
        List<SubmissionResponse> submissions = judgeService.getSubmissionHistory(id, userId);

        return ResponseEntity.ok(
                ApiResponse.<List<SubmissionResponse>>builder()
                        .message("Submissions retrieved successfully")
                        .result(submissions)
                        .build()
        );
    }

    // ── Helpers ──────────────────────────────────────────────

    /**
     * Extract userId from Authentication.
     * authentication.getName() returns email (JWT subject), so we look up the User entity.
     */
    private Long extractUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) throw new AppException(ErrorCode.UNAUTHORIZED);
        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .map(user -> user.getId())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    private String getClientIp(HttpServletRequest request) {
        // Trusted proxy handling belongs to the servlet container configuration.
        return request.getRemoteAddr();
    }
}
