package com.luyenladau.common.dto.request.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleLoginRequest {

    @NotBlank(message = "Google ID token is required")
    @jakarta.validation.constraints.Size(max = 10000)
    private String idToken;

    @jakarta.validation.constraints.Size(max = 128)
    private String currentPassword;
}
