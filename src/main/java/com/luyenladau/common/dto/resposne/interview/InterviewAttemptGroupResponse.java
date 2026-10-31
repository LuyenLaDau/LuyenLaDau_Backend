package com.luyenladau.common.dto.resposne.interview;

import java.time.Instant;
import java.util.List;

public record InterviewAttemptGroupResponse(InterviewAttemptResponse original,
        List<InterviewAttemptResponse> retries, Instant lastPracticedAt) {}
