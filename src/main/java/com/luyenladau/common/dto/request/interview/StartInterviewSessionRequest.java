package com.luyenladau.common.dto.request.interview;

import com.luyenladau.domain.interview.enums.SeniorityLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartInterviewSessionRequest {
    private UUID userId;
    private String personaCode;
    private UUID cvId;
    private UUID jdId;
    private String targetRole;
    private SeniorityLevel seniorityLevel;
}
