package com.luyenladau.domain.evaluation.service;

import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import com.luyenladau.integration.ai.client.AiFeginClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EvaluationService {

    private final AiFeginClient aiFeginClient;

    public ScenarioAResponse processScenarioAEvaluation(ScenarioARequest scenarioARequest) {
        //business logic for scenario A
        return aiFeginClient.evaluateScenarioA(scenarioARequest);
    }

    public ScenarioBResponse processScenarioBEvaluation(ScenarioBRequest scenarioBRequest) {
        //business logic for scenario B
        return aiFeginClient.evaluateScenarioB(scenarioBRequest);
    }
}
