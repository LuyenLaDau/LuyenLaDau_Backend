package com.luyenladau.integration.ai.client;

import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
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

}
