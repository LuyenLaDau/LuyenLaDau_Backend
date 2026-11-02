package com.luyenladau.domain.questionbank.controller;

import com.luyenladau.common.dto.request.questionbank.CreateQuestionBankRequest;
import com.luyenladau.common.dto.request.questionbank.UpdateQuestionBankRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankFiltersResponse;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankResponse;
import com.luyenladau.domain.questionbank.service.QuestionBankService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping({"/admin/question-bank", "/admin/questions"})
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminQuestionBankController {

    private final QuestionBankService questionBankService;

    /**
     * GET /admin/question-bank?category=...&level=...&domain=...&keyword=...&page=0&size=10
     * Paginated list of questions with optional filters.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getQuestions(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Page<QuestionBankResponse> questionPage = questionBankService.getAdminQuestions(
                category, level, domain, keyword, page, size);

        Map<String, Object> result = new HashMap<>();
        result.put("content", questionPage.getContent());
        result.put("totalElements", questionPage.getTotalElements());
        result.put("totalPages", questionPage.getTotalPages());
        result.put("currentPage", questionPage.getNumber());
        result.put("pageSize", questionPage.getSize());

        return ResponseEntity.ok(
                ApiResponse.<Map<String, Object>>builder()
                        .message("Questions retrieved successfully")
                        .result(result)
                        .build()
        );
    }

    /**
     * GET /admin/question-bank/{id}
     * Get a single question's detail.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<QuestionBankResponse>> getQuestionById(@PathVariable UUID id) {
        QuestionBankResponse question = questionBankService.getAdminQuestionById(id);
        return ResponseEntity.ok(
                ApiResponse.<QuestionBankResponse>builder()
                        .message("Question retrieved successfully")
                        .result(question)
                        .build()
        );
    }

    /**
     * POST /admin/question-bank
     * Create a new question.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<QuestionBankResponse>> createQuestion(
            @Valid @RequestBody CreateQuestionBankRequest request) {

        QuestionBankResponse created = questionBankService.createQuestion(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<QuestionBankResponse>builder()
                        .message("Question created successfully")
                        .result(created)
                        .build()
        );
    }

    /**
     * POST /admin/question-bank/batch
     * Batch import questions (e.g. from JSON).
     */
    @PostMapping("/batch")
    public ResponseEntity<ApiResponse<List<QuestionBankResponse>>> batchCreateQuestions(
            @Valid @RequestBody @Size(min = 1, max = 100, message = "Import must contain between 1 and 100 questions")
            List<@NotNull(message = "Question must not be null") @Valid CreateQuestionBankRequest> requests) {

        List<QuestionBankResponse> createdList = questionBankService.batchCreateQuestions(requests);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<List<QuestionBankResponse>>builder()
                        .message("Batch imported " + createdList.size() + " questions successfully")
                        .result(createdList)
                        .build()
        );
    }

    /**
     * PUT /admin/question-bank/{id}
     * Update an existing question.
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<QuestionBankResponse>> updateQuestion(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateQuestionBankRequest request) {

        QuestionBankResponse updated = questionBankService.updateQuestion(id, request);
        return ResponseEntity.ok(
                ApiResponse.<QuestionBankResponse>builder()
                        .message("Question updated successfully")
                        .result(updated)
                        .build()
        );
    }

    /**
     * DELETE /admin/question-bank/{id}
     * Delete a question.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteQuestion(@PathVariable UUID id) {
        questionBankService.deleteQuestion(id);
        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .message("Question archived successfully")
                        .build()
        );
    }

    /**
     * GET /admin/question-bank/filters
     * Distinct filter options.
     */
    @GetMapping("/filters")
    public ResponseEntity<ApiResponse<QuestionBankFiltersResponse>> getFilters() {
        QuestionBankFiltersResponse filters = questionBankService.getAdminFilters();
        return ResponseEntity.ok(
                ApiResponse.<QuestionBankFiltersResponse>builder()
                        .message("Filters retrieved successfully")
                        .result(filters)
                        .build()
        );
    }

    @PutMapping("/{id}/status")
    public ApiResponse<QuestionBankResponse> status(@PathVariable UUID id, @Valid @RequestBody com.luyenladau.common.dto.request.ContentStatusRequest request) {
        return ApiResponse.<QuestionBankResponse>builder().result(questionBankService.setStatus(id, request.status(), request.version())).build();
    }
}
