package com.luyenladau.domain.interview.controller;

import com.luyenladau.common.dto.request.interview.StartInterviewSessionRequest;
import com.luyenladau.common.dto.request.interview.SubmitTurnRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewFeedbackResponse;
import com.luyenladau.common.dto.resposne.interview.InterviewSessionDetailResponse;
import com.luyenladau.common.dto.resposne.interview.SessionMessageResponse;
import com.luyenladau.domain.interview.service.InterviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("interviews")
public class InterviewController {

    private final InterviewService interviewService;

    @PostMapping("/start")
    public ApiResponse<InterviewSessionDetailResponse> startSession(@Valid @RequestBody StartInterviewSessionRequest request) {
        InterviewSessionDetailResponse response = interviewService.startSession(request);
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/{sessionId}/turns")
    public ApiResponse<SessionMessageResponse> submitTurn(
            @PathVariable UUID sessionId,
            @Valid @RequestBody SubmitTurnRequest request) {
        SessionMessageResponse response = interviewService.submitTurn(sessionId, request);
        return ApiResponse.<SessionMessageResponse>builder()
                .result(response)
                .build();
    }

    @PostMapping("/{sessionId}/finish")
    public ApiResponse<InterviewFeedbackResponse> finishSession(@PathVariable UUID sessionId) {
        InterviewFeedbackResponse response = interviewService.finishSession(sessionId);
        return ApiResponse.<InterviewFeedbackResponse>builder()
                .result(response)
                .build();
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<InterviewSessionDetailResponse> getSessionDetail(@PathVariable UUID sessionId) {
        InterviewSessionDetailResponse response = interviewService.getSessionDetail(sessionId);
        return ApiResponse.<InterviewSessionDetailResponse>builder()
                .result(response)
                .build();
    }

    @GetMapping("/{sessionId}/feedback")
    public ApiResponse<InterviewFeedbackResponse> getSessionFeedback(@PathVariable UUID sessionId) {
        InterviewFeedbackResponse response = interviewService.getSessionFeedback(sessionId);
        return ApiResponse.<InterviewFeedbackResponse>builder()
                .result(response)
                .build();
    }
}
