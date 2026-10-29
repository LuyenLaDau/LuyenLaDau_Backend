package com.luyenladau.domain.questionbank.controller;

import com.luyenladau.common.dto.request.questionbank.CreateQuestionBankRequest;
import com.luyenladau.common.dto.request.questionbank.UpdateQuestionBankRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankFiltersResponse;
import com.luyenladau.common.dto.resposne.questionbank.QuestionBankResponse;
import com.luyenladau.domain.questionbank.service.QuestionBankService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/question-bank", "/api/question-bank"})
public class QuestionBankController {

    private final QuestionBankService questionBankService;

    /**
     * GET /question-bank?category=...&level=...&domain=...&keyword=...&page=0&size=12
     * Returns paginated questions with optional filters.
     */
    @GetMapping
    public ApiResponse<Page<QuestionBankResponse>> getQuestions(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        Page<QuestionBankResponse> result = questionBankService.getQuestions(
                category, level, domain, keyword, page, size
        );
        return ApiResponse.<Page<QuestionBankResponse>>builder()
                .result(result)
                .build();
    }

    /**
     * GET /question-bank/{id}
     */
    @GetMapping("/{id}")
    public ApiResponse<QuestionBankResponse> getQuestionById(@PathVariable UUID id) {
        QuestionBankResponse response = questionBankService.getQuestionById(id);
        return ApiResponse.<QuestionBankResponse>builder()
                .result(response)
                .build();
    }

    /**
     * POST /question-bank
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<QuestionBankResponse> createQuestion(
            @Valid @RequestBody CreateQuestionBankRequest request
    ) {
        QuestionBankResponse response = questionBankService.createQuestion(request);
        return ApiResponse.<QuestionBankResponse>builder()
                .result(response)
                .build();
    }

    /**
     * PUT /question-bank/{id}
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<QuestionBankResponse> updateQuestion(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateQuestionBankRequest request
    ) {
        QuestionBankResponse response = questionBankService.updateQuestion(id, request);
        return ApiResponse.<QuestionBankResponse>builder()
                .result(response)
                .build();
    }

    /**
     * DELETE /question-bank/{id}
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteQuestion(@PathVariable UUID id) {
        questionBankService.deleteQuestion(id);
        return ApiResponse.<Void>builder()
                .message("Question deleted successfully")
                .build();
    }

    /**
     * GET /question-bank/filters
     * Returns distinct categories, levels, domains for the frontend filter dropdowns.
     */
    @GetMapping("/filters")
    public ApiResponse<QuestionBankFiltersResponse> getFilters() {
        QuestionBankFiltersResponse response = questionBankService.getFilters();
        return ApiResponse.<QuestionBankFiltersResponse>builder()
                .result(response)
                .build();
    }
}
