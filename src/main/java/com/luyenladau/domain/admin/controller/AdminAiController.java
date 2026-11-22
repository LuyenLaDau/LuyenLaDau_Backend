package com.luyenladau.domain.admin.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.domain.admin.service.AdminAiService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import org.springframework.http.HttpStatus;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/ai")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAiController {
    private final AdminAiService ai;

    @GetMapping
    public ApiResponse<AdminAiService.Status> status() {
        return ApiResponse.<AdminAiService.Status>builder().result(ai.status()).build();
    }

    public record InferenceTestRequest(
            @NotBlank(message = "Vui lòng nhập nội dung chạy thử.")
            @Size(max = 1000, message = "Nội dung chạy thử tối đa 1.000 ký tự.") String prompt) {}

    @PostMapping("/test")
    public ApiResponse<AdminAiService.TestResult> test(@Valid @RequestBody InferenceTestRequest request) {
        return ApiResponse.<AdminAiService.TestResult>builder().result(ai.test(request.prompt())).build();
    }

    public record DocumentRequest(
            @NotBlank(message = "Vui lòng nhập nội dung tài liệu.")
            @Size(max = 4000, message = "Nội dung tài liệu tối đa 4.000 ký tự.") String content,
            @NotNull Map<String, Object> metadata) {}
    public record DocumentUpdateRequest(
            @NotBlank(message = "Vui lòng nhập nội dung tài liệu.")
            @Size(max = 4000, message = "Nội dung tài liệu tối đa 4.000 ký tự.") String content,
            @NotNull Map<String, Object> metadata,
            @NotNull @Pattern(regexp = "[0-9a-f]{64}") String version) {}

    @GetMapping("/knowledge")
    public ApiResponse<AdminAiService.KnowledgePage> knowledge(
            @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(48) int size,
            @RequestParam(defaultValue = "") @Size(max = 200) String keyword) {
        return ApiResponse.<AdminAiService.KnowledgePage>builder().result(ai.knowledge(page, size, keyword)).build();
    }

    @PostMapping("/knowledge") @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AdminAiService.KnowledgeDocument> createDocument(@Valid @RequestBody DocumentRequest request) {
        return ApiResponse.<AdminAiService.KnowledgeDocument>builder().result(ai.createDocument(request.content(), request.metadata())).build();
    }

    @PutMapping("/knowledge/{id}")
    public ApiResponse<AdminAiService.KnowledgeDocument> updateDocument(@PathVariable @Min(1) long id,
            @Valid @RequestBody DocumentUpdateRequest request) {
        return ApiResponse.<AdminAiService.KnowledgeDocument>builder().result(ai.updateDocument(id, request.content(), request.metadata(), request.version())).build();
    }

    @DeleteMapping("/knowledge/{id}")
    public ApiResponse<Void> deleteDocument(@PathVariable @Min(1) long id, @RequestParam @Pattern(regexp = "[0-9a-f]{64}") String version) {
        ai.deleteDocument(id, version);
        return ApiResponse.<Void>builder().build();
    }
}
