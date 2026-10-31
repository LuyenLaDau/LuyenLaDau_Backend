package com.luyenladau.domain.evaluation.controller;

import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import com.luyenladau.domain.evaluation.dto.CvEvaluationHistoryItemResponse;
import com.luyenladau.domain.evaluation.dto.CvEvaluationResponse;
import com.luyenladau.domain.evaluation.dto.CvPresignUploadResponse;
import com.luyenladau.domain.evaluation.service.EvaluationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/evaluations", "/api/evaluations"})
public class EvaluationController {

    private final EvaluationService evaluationService;
    private final com.luyenladau.domain.auth.service.CurrentUserService currentUser;

    @GetMapping("/cv/presign-upload")
    public ApiResponse<CvPresignUploadResponse> getCvPresignUpload() {
        CvPresignUploadResponse response = evaluationService.generateCvPresignUpload();
        return ApiResponse.<CvPresignUploadResponse>builder().result(response).build();
    }

    @PostMapping("/scenario-a")
    public ApiResponse<ScenarioAResponse> evaluateScenarioA(@RequestBody ScenarioARequest scenarioARequest){
        ScenarioAResponse response = evaluationService.processScenarioAEvaluation(scenarioARequest);
        return ApiResponse.<ScenarioAResponse>builder().result(response).build();
    }

    @PostMapping("/scenario-b")
    public ApiResponse<ScenarioBResponse> evaluateScenarioB(@RequestBody ScenarioBRequest scenarioBRequest){
        ScenarioBResponse response = evaluationService.processScenarioBEvaluation(scenarioBRequest);
        return ApiResponse.<ScenarioBResponse>builder().result(response).build();
    }

    @PostMapping(value = "/cv/rate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CvEvaluationResponse> rateCv(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "target_role", defaultValue = "Software Engineer") String targetRole,
            @RequestParam(value = "job_description", required = false) String jobDescription,
            @RequestParam(value = "file_url", required = false) String fileUrl,
            @RequestParam(value = "request_id", required = false) UUID requestId
    ) {
        Long userId = currentUser.requireId();
        CvEvaluationResponse response = evaluationService.rateCv(file, targetRole, jobDescription, fileUrl, userId, requestId);
        return ApiResponse.<CvEvaluationResponse>builder().result(response).build();
    }

    @GetMapping("/cv/history")
    public ApiResponse<List<CvEvaluationHistoryItemResponse>> getCvHistory() {
        Long userId = currentUser.requireId();
        List<CvEvaluationHistoryItemResponse> list = evaluationService.getCvEvaluationHistory(userId);
        return ApiResponse.<List<CvEvaluationHistoryItemResponse>>builder().result(list).build();
    }

    @GetMapping("/cv/{id}")
    public ApiResponse<CvEvaluationResponse> getCvDetail(@PathVariable("id") UUID id) {
        CvEvaluationResponse response = evaluationService.getCvEvaluationDetail(id, currentUser.requireId());
        return ApiResponse.<CvEvaluationResponse>builder().result(response).build();
    }

    @GetMapping("/cv/{id}/document")
    public org.springframework.http.ResponseEntity<byte[]> getCvDocument(@PathVariable UUID id) {
        var document = evaluationService.getDocument(id, currentUser.requireId());
        var type = document.getFileName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        return org.springframework.http.ResponseEntity.ok().contentType(type)
                .header("Cache-Control", "private, no-store")
                .header("Content-Disposition", org.springframework.http.ContentDisposition.inline()
                        .filename(document.getFileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(document.getFileContent());
    }
}
