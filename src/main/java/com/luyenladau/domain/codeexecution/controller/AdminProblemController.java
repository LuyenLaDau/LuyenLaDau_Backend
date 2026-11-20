package com.luyenladau.domain.codeexecution.controller;

import com.luyenladau.common.dto.request.codeexecution.CreateProblemRequest;
import com.luyenladau.common.dto.request.codeexecution.UpdateProblemRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.codeexecution.AdminProblemResponse;
import com.luyenladau.domain.codeexecution.service.AdminProblemService;
import com.luyenladau.domain.codeexecution.config.ExecutionLimits;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin/problems")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminProblemController {

    private final AdminProblemService adminProblemService;
    private final ExecutionLimits executionLimits;

    @GetMapping("/limits")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> getLimits() {
        return ResponseEntity.ok(ApiResponse.<Map<String, Integer>>builder()
                .result(Map.of("maxTimeLimitSeconds", executionLimits.getMaximumTimeLimitSeconds()))
                .build());
    }

    /**
     * GET /admin/problems?keyword=...&difficulty=...&category=...&page=0&size=10
     * Paginated list of problems with optional filters.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getProblems(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Page<AdminProblemResponse> problemPage = adminProblemService.getProblems(
                keyword, difficulty, category, page, size);

        Map<String, Object> result = new HashMap<>();
        result.put("content", problemPage.getContent());
        result.put("totalElements", problemPage.getTotalElements());
        result.put("totalPages", problemPage.getTotalPages());
        result.put("currentPage", problemPage.getNumber());
        result.put("pageSize", problemPage.getSize());

        return ResponseEntity.ok(
                ApiResponse.<Map<String, Object>>builder()
                        .message("Problems retrieved successfully")
                        .result(result)
                        .build()
        );
    }

    /**
     * GET /admin/problems/{id}
     * Get full problem detail (including hidden test cases).
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminProblemResponse>> getProblemById(@PathVariable Long id) {
        AdminProblemResponse problem = adminProblemService.getProblemById(id);
        return ResponseEntity.ok(
                ApiResponse.<AdminProblemResponse>builder()
                        .message("Problem retrieved successfully")
                        .result(problem)
                        .build()
        );
    }

    /**
     * POST /admin/problems
     * Create a new problem with test cases.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<AdminProblemResponse>> createProblem(
            @Valid @RequestBody CreateProblemRequest request) {

        AdminProblemResponse created = adminProblemService.createProblem(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<AdminProblemResponse>builder()
                        .message("Đã tạo bài tập.")
                        .result(created)
                        .build()
        );
    }

    /**
     * PUT /admin/problems/{id}
     * Update an existing problem.
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminProblemResponse>> updateProblem(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProblemRequest request) {

        AdminProblemResponse updated = adminProblemService.updateProblem(id, request);
        return ResponseEntity.ok(
                ApiResponse.<AdminProblemResponse>builder()
                        .message("Đã cập nhật bài tập.")
                        .result(updated)
                        .build()
        );
    }

    /**
     * DELETE /admin/problems/{id}
     * Delete an exercise from the catalog, retaining historical submissions.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteProblem(@PathVariable Long id) {
        adminProblemService.deleteProblem(id);
        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .message("Đã xóa bài tập và giữ nguyên lịch sử bài làm.")
                        .build()
        );
    }

    @PutMapping("/{id}/status")
    public ApiResponse<AdminProblemResponse> status(@PathVariable Long id, @Valid @RequestBody com.luyenladau.common.dto.request.ContentStatusRequest request) {
        return ApiResponse.<AdminProblemResponse>builder().result(adminProblemService.setStatus(id, request.status(), request.version())).build();
    }
}
