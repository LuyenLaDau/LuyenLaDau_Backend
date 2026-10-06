package com.luyenladau.domain.evaluation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvPresignUploadResponse {
    private String cloudName;
    private String apiKey;
    private long timestamp;
    private String signature;
    private String folder;
    private String uploadUrl;
    private boolean configured;
}
