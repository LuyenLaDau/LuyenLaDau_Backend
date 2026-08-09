package com.luyenladau.domain.auth.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.luyenladau.common.dto.request.auth.GoogleLoginRequest;
import com.luyenladau.common.dto.request.auth.LoginRequest;
import com.luyenladau.common.dto.request.auth.RegisterRequest;
import com.luyenladau.common.dto.request.auth.RefreshTokenRequest;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.common.enums.AuthProvider;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.auth.entity.RefreshToken;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final GoogleOAuth2Service googleOAuth2Service;

    /**
     * Register a new local user.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new AppException(ErrorCode.USERNAME_ALREADY_EXISTS);
        }

        User user = User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER)
                .authProvider(AuthProvider.LOCAL)
                .build();

        user = userRepository.save(user);
        log.info("User registered successfully: {}", user.getEmail());

        return generateAuthResponse(user);
    }

    /**
     * Authenticate with email + password.
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));

        if (user.getAuthProvider() != AuthProvider.LOCAL) {
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        log.info("User logged in successfully: {}", user.getEmail());
        return generateAuthResponse(user);
    }

    /**
     * Refresh access token using a valid refresh token.
     */
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        RefreshToken refreshToken = refreshTokenService.findByToken(request.getRefreshToken());
        refreshToken = refreshTokenService.verifyExpiration(refreshToken);

        User user = refreshToken.getUser();

        // Delete old refresh token and create new one (rotate)
        refreshTokenService.deleteByToken(request.getRefreshToken());

        UserDetails userDetails = buildUserDetails(user);
        String accessToken = jwtService.generateAccessToken(buildExtraClaims(user), userDetails);
        RefreshToken newRefreshToken = refreshTokenService.createRefreshToken(user.getId());

        log.info("Token refreshed for user: {}", user.getEmail());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(newRefreshToken.getToken())
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole().name())
                .build();
    }

    /**
     * Login/Register with Google OAuth2.
     * If the user doesn't exist, create a new one.
     * If the user exists (by googleId or email), log them in.
     */
    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request) {
        GoogleIdToken.Payload payload = googleOAuth2Service.verifyIdToken(request.getIdToken());

        String googleId = payload.getSubject();
        String email = payload.getEmail();
        String name = (String) payload.get("name");
        String pictureUrl = (String) payload.get("picture");

        // Try to find existing user by Google ID first, then by email
        User user = userRepository.findByGoogleId(googleId)
                .orElseGet(() -> userRepository.findByEmail(email)
                        .map(existingUser -> {
                            // Link Google account to existing local user
                            existingUser.setGoogleId(googleId);
                            existingUser.setAuthProvider(AuthProvider.GOOGLE);
                            if (existingUser.getAvatarUrl() == null) {
                                existingUser.setAvatarUrl(pictureUrl);
                            }
                            return userRepository.save(existingUser);
                        })
                        .orElseGet(() -> {
                            // Create new user from Google info
                            User newUser = User.builder()
                                    .email(email)
                                    .username(generateUniqueUsername(name))
                                    .googleId(googleId)
                                    .avatarUrl(pictureUrl)
                                    .role(Role.USER)
                                    .authProvider(AuthProvider.GOOGLE)
                                    .build();
                            return userRepository.save(newUser);
                        }));

        log.info("Google login successful for user: {}", user.getEmail());
        return generateAuthResponse(user);
    }

    /**
     * Logout - invalidate refresh token.
     */
    @Transactional
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.deleteByToken(request.getRefreshToken());
        log.info("User logged out, refresh token deleted");
    }

    /**
     * Get current user info from token.
     */
    public AuthResponse getCurrentUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        return AuthResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole().name())
                .build();
    }

    // ==================== Private Helpers ====================

    private AuthResponse generateAuthResponse(User user) {
        UserDetails userDetails = buildUserDetails(user);
        String accessToken = jwtService.generateAccessToken(buildExtraClaims(user), userDetails);
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getId());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole().name())
                .build();
    }

    private UserDetails buildUserDetails(User user) {
        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword() != null ? user.getPassword() : "",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }

    private Map<String, Object> buildExtraClaims(User user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId());
        claims.put("role", user.getRole().name());
        claims.put("username", user.getUsername());
        return claims;
    }

    private String generateUniqueUsername(String name) {
        if (name == null || name.isBlank()) {
            name = "user";
        }
        String baseUsername = name.replaceAll("\\s+", "").toLowerCase();
        String username = baseUsername;
        int counter = 1;
        while (userRepository.existsByUsername(username)) {
            username = baseUsername + counter;
            counter++;
        }
        return username;
    }
}
