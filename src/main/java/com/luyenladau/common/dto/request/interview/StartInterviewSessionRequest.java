package com.luyenladau.common.dto.request.interview;

import com.luyenladau.domain.interview.enums.SeniorityLevel;
import jakarta.validation.constraints.NotBlank;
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
    @jakarta.validation.constraints.Pattern(regexp = "chat|voice")
    @Builder.Default
    private String interviewMode = "chat";
    private UUID startRequestId;
    @jakarta.validation.constraints.Min(1)
    @jakarta.validation.constraints.Max(120)
    @Builder.Default
    private Integer durationMinutes = 15;
    @jakarta.validation.constraints.Pattern(regexp = "vi|en")
    @Builder.Default
    private String language = "vi";
    @Builder.Default
    private Boolean strictMode = false;
    @jakarta.validation.constraints.Size(max = 8)
    private java.util.List<@jakarta.validation.constraints.Size(max = 100) String> focusAreas;
    @NotBlank(message = "Persona code must not be blank")
    private String personaCode;
    private UUID cvId;
    private UUID jdId;
    @jakarta.validation.constraints.Size(max = 100)
    private String targetRole;
    private SeniorityLevel seniorityLevel;
    @jakarta.validation.constraints.Size(max = 12000)
    private String jobDescription;
    @jakarta.validation.constraints.Size(max = 12000)
    private String plainTextNotes;
    @jakarta.validation.constraints.Size(max = 40000)
    private String cvMarkdown;
}
