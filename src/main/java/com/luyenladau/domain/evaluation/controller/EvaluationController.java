7-package com.luyenladau.domain.evaluation.controller;

import com.luyenladau.domain.evaluation.service.EvaluationService;
import com.luyenladau.common.dto.request.ai.AiEvaluationRequest;
import com.luyenladau.common.dto.resposne.ai.AiEvaluationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/evaluations")
@RequiredArgsConstructor
public class EvaluationController {

    private final EvaluationService evaluationService;

    @PostMapping("/submit")
    public ResponseEntity<AiEvaluationResponse> submitCandidateAnswer(@RequestBody AiEvaluationRequest request) {
        AiEvaluationResponse response = evaluationService.processEvaluation(request);
        return ResponseEntity.ok(response);
    }
}
