package com.luyenladau.common.dto.resposne.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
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
public class AdminUserResponse {

    private Long id;
    private String username;
    private String email;
    private String avatarUrl;
    private String role;
    private String authProvider;
    private boolean enabled;
    private boolean aiEnabled;
    private boolean emailVerified;
    private boolean registrationPending;
    private String disabledReason;
    private java.time.Instant disabledAt;
    private java.time.Instant lastLoginAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
