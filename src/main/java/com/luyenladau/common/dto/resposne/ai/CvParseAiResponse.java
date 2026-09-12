package com.luyenladau.common.dto.resposne.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvParseAiResponse {

    /** "success" or "error" */
    private String status;

    /** Extracted CV content in Markdown format */
    @JsonProperty("markdown_text")
    private String markdownText;

    /** Error message when status == "error" */
    private String message;

    public boolean isSuccess() {
        return "success".equalsIgnoreCase(status) && markdownText != null && !markdownText.isBlank();
    }
}
