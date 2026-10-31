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
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @jakarta.validation.constraints.Size(max = 255)
    private String email;

    @NotBlank(message = "Password is required")
    @jakarta.validation.constraints.Size(max = 128)
    private String password;
}
