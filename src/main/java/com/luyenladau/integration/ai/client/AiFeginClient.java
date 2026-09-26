package com.luyenladau.integration.ai.client;

import com.luyenladau.common.dto.request.ai.InterviewFinalizeAiRequest;

import com.luyenladau.common.dto.request.ai.InterviewStartAiRequest;
import com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest;
import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ai.CvParseAiResponse;
import com.luyenladau.common.dto.resposne.ai.CvRateAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewFinalizeAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewStartAiResponse;
import com.luyenladau.common.dto.resposne.ai.InterviewTurnAiResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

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

    /**
     * Calls Python AI Service to convert CV file (PDF/DOCX) into Markdown text via MarkItDown.
     * Uses multipart/form-data — the file field name must match FastAPI's parameter name ("file").
     */
    @PostMapping(value = "mock-interview/parse-cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CvParseAiResponse parseCv(@RequestPart("file") MultipartFile file);

    /**
     * Calls Python AI Service to evaluate CV against target role and JD.
     * Uses multipart/form-data with file, target_role, job_description.
     */
    @PostMapping(value = "evaluate/cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CvRateAiResponse rateCv(
            @RequestPart("file") MultipartFile file,
            @RequestPart("target_role") String targetRole,
            @RequestPart(value = "job_description", required = false) String jobDescription
    );

}



