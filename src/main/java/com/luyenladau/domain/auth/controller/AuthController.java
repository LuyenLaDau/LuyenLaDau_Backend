package com.luyenladau.domain.auth.controller;

import com.luyenladau.common.dto.request.auth.GoogleLoginRequest;
import com.luyenladau.common.dto.request.auth.LoginRequest;
import com.luyenladau.common.dto.request.auth.RefreshTokenRequest;
import com.luyenladau.common.dto.request.auth.RegisterRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.common.dto.resposne.auth.RegistrationResponse;
import com.luyenladau.domain.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegistrationResponse>> register(@Valid @RequestBody RegisterRequest request) {
        RegistrationResponse registration = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<RegistrationResponse>builder()
                        .message("Vui lòng nhập mã OTP được gửi qua email để hoàn tất đăng ký.")
                        .result(registration)
                        .build()
        );
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse authResponse = authService.login(request);
        return ResponseEntity.ok(
                ApiResponse.<AuthResponse>builder()
                        .message("Login successful")
                        .result(authResponse)
                        .build()
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse authResponse = authService.refreshToken(request);
        return ResponseEntity.ok(
                ApiResponse.<AuthResponse>builder()
                        .message("Token refreshed successfully")
                        .result(authResponse)
                        .build()
        );
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        AuthResponse authResponse = authService.googleLogin(request);
        return ResponseEntity.ok(
                ApiResponse.<AuthResponse>builder()
                        .message("Google login successful")
                        .result(authResponse)
                        .build()
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .message("Logged out successfully")
                        .build()
        );
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse>> getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        }
        AuthResponse authResponse = authService.getCurrentUser(authentication.getName());
        return ResponseEntity.ok(
                ApiResponse.<AuthResponse>builder()
                        .message("User info retrieved successfully")
                        .result(authResponse)
                        .build()
        );
    }

    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Auth Service domain active");
    }
}
