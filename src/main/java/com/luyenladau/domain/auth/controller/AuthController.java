package com.luyenladau.domain.auth.controller;

import com.luyenladau.common.dto.request.auth.GoogleLoginRequest;
import com.luyenladau.common.dto.request.auth.LoginRequest;
import com.luyenladau.common.dto.request.auth.RefreshTokenRequest;
import com.luyenladau.common.dto.request.auth.RegisterRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.common.dto.resposne.auth.RegistrationResponse;
import com.luyenladau.domain.auth.service.AuthService;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String REFRESH_COOKIE = "lld_refresh_token";
    private static final String ACCESS_COOKIE = "lld_access_token";
    private final AuthService authService;
    @Value("${jwt.refresh-token-expiration-ms}") private long refreshTokenExpirationMs;
    @Value("${app.cors.allowed-origins}") private String allowedOrigins;
    @Value("${app.auth.refresh-cookie-path:/auth}") private String refreshCookiePath;
    @Value("${app.auth.refresh-cookie-secure:false}") private boolean secureRefreshCookie;
    @Value("${jwt.access-token-expiration-ms}") private long accessTokenExpirationMs;

    private ResponseCookie accessCookie(String token, boolean secure) {
        return ResponseCookie.from(ACCESS_COOKIE, token).httpOnly(true).secure(secure)
                .sameSite("Strict").path("/")
                .maxAge(java.time.Duration.ofMillis(accessTokenExpirationMs)).build();
    }

    private ResponseCookie refreshCookie(String token, boolean secure) {
        return ResponseCookie.from(REFRESH_COOKIE, token).httpOnly(true).secure(secure)
                .sameSite("Strict").path(refreshCookiePath)
                .maxAge(java.time.Duration.ofMillis(refreshTokenExpirationMs)).build();
    }

    private ResponseCookie clearCookie(String path, boolean secure) {
        return ResponseCookie.from(REFRESH_COOKIE, "").httpOnly(true).secure(secure)
                .sameSite("Strict").path(path).maxAge(0).build();
    }

    private ResponseEntity<ApiResponse<AuthResponse>> session(AuthResponse response, String message, HttpServletRequest request) {
        String refreshToken = response.getRefreshToken();
        String accessToken = response.getAccessToken();
        response.setRefreshToken(null);
        response.setAccessToken(null);
        boolean secure = secureRefreshCookie || request.isSecure();
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").header(HttpHeaders.SET_COOKIE,
                        clearCookie("/", secureRefreshCookie || request.isSecure()).toString(),
                        refreshCookie(refreshToken, secure).toString(),
                        accessCookie(accessToken, secure).toString())
                .body(ApiResponse.<AuthResponse>builder().message(message).result(response).build());
    }

    private void requireAllowedOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null || java.util.Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).noneMatch(origin::equals)) throw new AppException(ErrorCode.ACCESS_DENIED);
    }

    private RefreshTokenRequest cookieRequest(String token) {
        if (token == null || token.isBlank()) throw new AppException(ErrorCode.INVALID_TOKEN);
        return RefreshTokenRequest.builder().refreshToken(token).build();
    }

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
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        AuthResponse authResponse = authService.login(request);
        return session(authResponse, "Login successful", httpRequest);
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @CookieValue(name = REFRESH_COOKIE, required = false) String token, HttpServletRequest request) {
        requireAllowedOrigin(request);
        return session(authService.refreshToken(cookieRequest(token)), "Token refreshed successfully", request);
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<AuthResponse>> googleLogin(@Valid @RequestBody GoogleLoginRequest request, HttpServletRequest httpRequest) {
        AuthResponse authResponse = authService.googleLogin(request);
        return session(authResponse, "Google login successful", httpRequest);
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String token, HttpServletRequest request) {
        requireAllowedOrigin(request);
        if (token != null && !token.isBlank()) authService.logout(cookieRequest(token));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,
                clearCookie(refreshCookiePath, secureRefreshCookie || request.isSecure()).toString(),
                clearCookie("/", secureRefreshCookie || request.isSecure()).toString(),
                ResponseCookie.from(ACCESS_COOKIE, "").httpOnly(true).secure(secureRefreshCookie || request.isSecure())
                        .sameSite("Strict").path("/").maxAge(0).build().toString()).body(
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
