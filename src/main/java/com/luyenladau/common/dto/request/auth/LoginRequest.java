package com.luyenladau.common.dto.request.auth;

import com.fasterxml.jackson.annotation.JsonAlias;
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

    @NotBlank(message = "Email or username is required")
    @jakarta.validation.constraints.Size(max = 255)
    @JsonAlias({"email", "username"})
    private String identifier;

    @NotBlank(message = "Password is required")
    @jakarta.validation.constraints.Size(max = 128)
    private String password;
}
