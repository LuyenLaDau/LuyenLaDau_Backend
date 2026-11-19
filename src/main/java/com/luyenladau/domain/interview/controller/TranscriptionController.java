package com.luyenladau.domain.interview.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.domain.auth.service.CurrentUserService;
import com.luyenladau.domain.interview.service.InterviewService;
import com.luyenladau.domain.interview.service.TranscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/interviews", "/api/interviews"})
public class TranscriptionController {
    private final InterviewService interviews;
    private final CurrentUserService currentUser;
    private final TranscriptionService transcriptions;

    @PostMapping(value = "/{sessionId}/transcriptions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<JsonNode> transcribe(@PathVariable UUID sessionId, @RequestParam("file") MultipartFile file) {
        var session = interviews.getSessionDetail(sessionId, currentUser.requireId());
        return ApiResponse.<JsonNode>builder()
                .result(transcriptions.transcribe(file, session.getLanguage())).build();
    }
}
