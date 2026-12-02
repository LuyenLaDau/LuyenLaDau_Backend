package com.luyenladau.common.dto.resposne.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {

    @JsonIgnore private String accessToken;
    @JsonIgnore private String refreshToken;
    private Long userId;
    private String username;
    private String email;
    private String avatarUrl;
    private String role;
    private LocalDateTime createdAt;
    private String authProvider;
    private Boolean hasPassword;
    private Boolean googleLinked;
    private Boolean emailVerified;
    private Boolean emailDeliveryAvailable;
}
