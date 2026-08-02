package com.luyenladau.integration.ai.client;

import com.luyenladau.common.dto.request.ai.InterviewFinalizeAiRequest;

import com.luyenladau.common.dto.request.ai.InterviewStartAiRequest;
import com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest;
import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ai.InterviewFinalizeAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewStartAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewTurnAiResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "ai-client",
        url = "${ai.service.base-url}"
)
public interface AiFeginClient {

    @PostMapping("evaluate/first-scenario")
    ScenarioAResponse evaluateScenarioA(@RequestBody ScenarioARequest request);

    @PostMapping("evaluate/second-scenario")
    ScenarioBResponse evaluateScenarioB(@RequestBody ScenarioBRequest request);

    @PostMapping("mock-interview/start")
    InterviewStartAiResponse startInterviewSession(@RequestBody InterviewStartAiRequest request);

    @PostMapping("mock-interview/turn")
    InterviewTurnAiResponse processInterviewTurn(@RequestBody InterviewTurnAiRequest request);

    @PostMapping("mock-interview/finalize-feedback")
    InterviewFinalizeAiResponse finalizeInterviewFeedback(@RequestBody InterviewFinalizeAiRequest request);

}

