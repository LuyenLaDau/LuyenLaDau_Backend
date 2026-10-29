package com.luyenladau.domain.codeexecution.service;

import com.luyenladau.common.dto.request.codeexecution.SubmissionRequest;
import com.luyenladau.common.dto.resposne.codeexecution.SubmissionResponse;

public interface SubmissionService {

    /**
     * Create a new submission. In Phase 2 this runs synchronously;
     * later phases will push to RabbitMQ for async processing.
     *
     * @param request  the submission request
     * @param userId   the authenticated user's ID (nullable for guest)
     * @param clientIp the client's IP address for audit
     * @return the submission response with ID and initial status
     */
    SubmissionResponse createSubmission(SubmissionRequest request, Long userId, String clientIp);

    /**
     * Get a submission by ID.
     *
     * @param submissionId the submission UUID
     * @return the submission response with current results
     */
    SubmissionResponse getSubmission(String submissionId, Long userId);
}
