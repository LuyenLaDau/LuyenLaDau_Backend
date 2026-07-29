package com.luyenladau.domain.evaluation.controller;

import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import com.luyenladau.domain.evaluation.service.EvaluationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("evaluations")
public class EvaluationController {

    private final EvaluationService evaluationService;

    @PostMapping("/scenario-a")
    public ApiResponse<ScenarioAResponse> evaluateScenarioA(@RequestBody ScenarioARequest scenarioARequest){
        ScenarioAResponse response = evaluationService.processScenarioAEvaluation(
                scenarioARequest);
        return ApiResponse.<ScenarioAResponse>builder().result(response).build();
    }

    @PostMapping("/scenario-b")
    public ApiResponse<ScenarioBResponse> evaluateScenarioB(@RequestBody ScenarioBRequest scenarioBRequest){
        ScenarioBResponse response = evaluationService.processScenarioBEvaluation(scenarioBRequest);

        return ApiResponse.<ScenarioBResponse>builder().result(response).build();
    }

}
