package com.luyenladau.domain.evaluation.controller;

import com.luyenladau.domain.evaluation.service.EvaluationService;
import com.luyenladau.integration.ai.dto.AiEvaluationRequest;
import com.luyenladau.integration.ai.dto.AiEvaluationResponse;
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
