package com.luyenladau.domain.auth.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.luyenladau.common.dto.request.auth.*;
import com.luyenladau.common.dto.resposne.auth.AuthResponse;
import com.luyenladau.common.dto.resposne.auth.RegistrationResponse;
import com.luyenladau.common.enums.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final GoogleOAuth2Service googleOAuth2Service;
    private final ApplicationEventPublisher events;
    private final AccountMailService mail;
    public record Registered(Long userId) {}

    public static String normalizeEmail(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        mail.requireReady();
        String email = normalizeEmail(request.getEmail());
        var existing = resolveEmail(email);
        if (existing.isPresent()) throw new AppException(existing.get().getPassword() == null
                ? ErrorCode.EMAIL_REGISTERED_WITH_GOOGLE : ErrorCode.EMAIL_ALREADY_EXISTS);
        String username = request.getUsername().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) throw new AppException(ErrorCode.USERNAME_ALREADY_EXISTS);
        User user = userRepository.save(User.builder().username(username).email(email)
                .password(passwordEncoder.encode(request.getPassword())).role(Role.USER).authProvider(AuthProvider.LOCAL).registrationPending(true).build());
        events.publishEvent(new Registered(user.getId()));
        return new RegistrationResponse(user.getEmail(), true);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String identifier = request.getIdentifier().trim();
        User found = (identifier.contains("@") ? resolveEmail(normalizeEmail(identifier))
                : unambiguous(userRepository.findAllByUsernameIgnoreCase(identifier)))
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));
        User user = locked(found.getId());
        if (user.getPassword() == null) throw new AppException(ErrorCode.ACCOUNT_GOOGLE_ONLY);
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        if (!user.isEnabled()) throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        if (user.isRegistrationPending()) throw new EmailVerificationRequiredException(user.getEmail());
        user.setLastLoginAt(java.time.Instant.now());
        return issueSession(user);
    }

    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        // Lock the user before the refresh-token row, consistently with password/reset/logout-all.
        User user = locked(refreshTokenService.ownerId(request.getRefreshToken()));
        var token = refreshTokenService.verifyExpiration(refreshTokenService.findByToken(request.getRefreshToken()));
        if (!token.getUser().getId().equals(user.getId())) throw new AppException(ErrorCode.INVALID_TOKEN);
        refreshTokenService.deleteByToken(request.getRefreshToken());
        return issueSession(user);
    }

    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request) {
        var payload = verifiedGoogle(request.getIdToken());
        String subject = payload.getSubject(), email = normalizeEmail(payload.getEmail());
        var byGoogle = resolveGoogle(subject);
        User user;
        if (byGoogle.isPresent()) {
            user = locked(byGoogle.get().getId());
            if (!subject.equals(user.getGoogleId())) throw new AppException(ErrorCode.GOOGLE_ACCOUNT_CONFLICT);
        } else {
            var byEmail = resolveEmail(email);
            if (byEmail.isPresent()) {
                user = locked(byEmail.get().getId());
                if (user.getGoogleId() != null && !subject.equals(user.getGoogleId())) throw new AppException(ErrorCode.GOOGLE_ACCOUNT_CONFLICT);
                if (user.getGoogleId() == null) {
                    if (!canLinkGoogleWithoutPassword(user, payload)) {
                        if (request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()) throw new AppException(ErrorCode.GOOGLE_LINK_REQUIRED);
                        if (user.getPassword() == null || !passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) throw new AppException(ErrorCode.INVALID_CREDENTIALS);
                    }
                    user.setGoogleId(subject);
                }
            } else {
                user = User.builder().email(email).username(generateUniqueUsername((String) payload.get("name")))
                        .googleId(subject).avatarUrl((String) payload.get("picture")).role(Role.USER).build();
            }
        }
        // Google has verified this email; do not silently replace an established account email.
        if (normalizeEmail(user.getEmail()).equals(email)) { user.setEmailVerified(true); user.setRegistrationPending(false); }
        user.setAuthProvider(user.getPassword() == null ? AuthProvider.GOOGLE : AuthProvider.BOTH);
        if (user.getAvatarUrl() == null) user.setAvatarUrl((String) payload.get("picture"));
        user.setLastLoginAt(java.time.Instant.now());
        user = userRepository.save(user);
        return issueSession(user);
    }

    private boolean canLinkGoogleWithoutPassword(User user, GoogleIdToken.Payload payload) {
        // Keep password proof for unverified local registrations: their password
        // may have been chosen by someone who does not own the email address.
        if (!user.isEmailVerified() || user.isRegistrationPending()) return false;
        // A verified Google token proves current email ownership for Gmail and
        // Google Workspace. Third-party Google account emails need extra proof.
        return normalizeEmail(payload.getEmail()).endsWith("@gmail.com")
                || (payload.getHostedDomain() != null && !payload.getHostedDomain().isBlank());
    }

    public GoogleIdToken.Payload verifiedGoogle(String idToken) {
        var payload = googleOAuth2Service.verifyIdToken(idToken);
        if (payload == null || !Boolean.TRUE.equals(payload.getEmailVerified()) || payload.getSubject() == null
                || payload.getSubject().isBlank() || payload.getEmail() == null || payload.getEmail().isBlank()) {
            throw new AppException(ErrorCode.GOOGLE_AUTH_FAILED);
        }
        return payload;
    }

    @Transactional
    public void logout(RefreshTokenRequest request) { refreshTokenService.deleteByToken(request.getRefreshToken()); }

    @Transactional(readOnly = true)
    public AuthResponse getCurrentUser(String email) {
        return profile(userRepository.findByEmail(email).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND)));
    }

    public User locked(Long id) { return userRepository.findLockedById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND)); }
    public Optional<User> resolveEmail(String email) { return unambiguous(userRepository.findAllByEmailIgnoreCase(email)); }
    public Optional<User> resolveGoogle(String subject) { return unambiguous(userRepository.findAllByGoogleId(subject)); }
    private Optional<User> unambiguous(List<User> matches) {
        if (matches.size() > 1) throw new AppException(ErrorCode.ACCOUNT_IDENTITY_CONFLICT);
        return matches.stream().findFirst();
    }

    public AuthResponse profile(User user) {
        return AuthResponse.builder().userId(user.getId()).username(user.getUsername()).email(user.getEmail())
                .avatarUrl(user.getAvatarUrl()).role(user.getRole().name()).createdAt(user.getCreatedAt())
                .authProvider(user.getAuthProvider().name()).hasPassword(user.getPassword() != null)
                .googleLinked(user.getGoogleId() != null).emailVerified(user.isEmailVerified()).build();
    }

    public AuthResponse issueSession(User user) {
        if (!user.isEnabled()) throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        if (user.isRegistrationPending()) throw new AppException(ErrorCode.EMAIL_VERIFICATION_REQUIRED);
        var response = profile(user);
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", user.getId()); claims.put("role", user.getRole().name()); claims.put("username", user.getUsername());
        claims.put("sv", user.getSessionVersion() == null ? 0L : user.getSessionVersion());
        response.setAccessToken(jwtService.generateAccessToken(claims, new AccountPrincipal(user)));
        response.setRefreshToken(refreshTokenService.createRefreshToken(user.getId()).getToken());
        return response;
    }

    private String generateUniqueUsername(String name) {
        String base = Normalizer.normalize(name == null ? "user" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D').replaceAll("[^a-zA-Z0-9._-]", "").toLowerCase(Locale.ROOT);
        if (base.length() < 3) base = "user";
        base = base.substring(0, Math.min(32, base.length()));
        String candidate = base;
        while (userRepository.existsByUsernameIgnoreCase(candidate)) candidate = base + "_" + UUID.randomUUID().toString().substring(0, 8);
        return candidate;
    }
}
