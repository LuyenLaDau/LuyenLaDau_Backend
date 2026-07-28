package com.luyenladau.integration.ai.client;

import com.luyenladau.integration.ai.dto.AiEvaluationRequest;
import com.luyenladau.integration.ai.dto.AiEvaluationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@RequiredArgsConstructor
public class AiDownstreamClient {

    private final RestClient aiRestClient;

    public AiEvaluationResponse evaluateCandidateAnswer(AiEvaluationRequest request) {
        return aiRestClient.post()
                .uri("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AiEvaluationResponse.class);
    }
}
