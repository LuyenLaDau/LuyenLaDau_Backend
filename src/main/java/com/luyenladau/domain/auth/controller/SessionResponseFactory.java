package com.luyenladau.domain.auth.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class SessionResponseFactory {
    @Value("${jwt.refresh-token-expiration-ms}") private long refreshTokenExpirationMs;
    @Value("${jwt.access-token-expiration-ms}") private long accessTokenExpirationMs;
    @Value("${app.auth.refresh-cookie-path:/auth}") private String refreshCookiePath;
    @Value("${app.auth.refresh-cookie-secure:false}") private boolean secureRefreshCookie;

    public ResponseEntity<ApiResponse<AuthResponse>> create(AuthResponse response, String message, HttpServletRequest request) {
        String refreshToken = response.getRefreshToken();
        String accessToken = response.getAccessToken();
        response.setRefreshToken(null);
        response.setAccessToken(null);
        boolean secure = secureRefreshCookie || request.isSecure();
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").header(HttpHeaders.SET_COOKIE,
                        // Remove the refresh cookie used by older releases before setting its scoped replacement.
                        ResponseCookie.from("lld_refresh_token", "").httpOnly(true).secure(secure)
                                .sameSite("Strict").path("/").maxAge(0).build().toString(),
                        ResponseCookie.from("lld_refresh_token", refreshToken).httpOnly(true).secure(secure)
                                .sameSite("Strict").path(refreshCookiePath)
                                .maxAge(Duration.ofMillis(refreshTokenExpirationMs)).build().toString(),
                        ResponseCookie.from("lld_access_token", accessToken).httpOnly(true).secure(secure)
                                .sameSite("Strict").path("/")
                                .maxAge(Duration.ofMillis(accessTokenExpirationMs)).build().toString())
                .body(ApiResponse.<AuthResponse>builder().message(message).result(response).build());
    }
}
