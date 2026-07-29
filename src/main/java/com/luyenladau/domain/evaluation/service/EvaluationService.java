package com.luyenladau.domain.evaluation.service;

import com.luyenladau.integration.ai.client.AiDownstreamClient;
import com.luyenladau.common.dto.request.ai.AiEvaluationRequest;
import com.luyenladau.common.dto.resposne.ai.AiEvaluationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EvaluationService {

    private final AiDownstreamClient aiDownstreamClient;

    public AiEvaluationResponse processEvaluation(AiEvaluationRequest request) {
        // Business logic prior to calling AI (e.g. fetching question from DB, validating)
        return aiDownstreamClient.evaluateCandidateAnswer(request);
    }
}
