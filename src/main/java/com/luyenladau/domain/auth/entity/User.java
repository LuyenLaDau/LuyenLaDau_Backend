package com.luyenladau.domain.auth.entity;

import com.luyenladau.common.enums.AuthProvider;
import com.luyenladau.common.enums.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String username;

    @Column(unique = true, nullable = false)
    private String email;

    /**
     * Password is nullable because Google OAuth users don't have one.
     */
    @Column(nullable = true)
    private String password;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_provider", nullable = false)
    @Builder.Default
    private AuthProvider authProvider = AuthProvider.LOCAL;

    @Column(name = "google_id", unique = true)
    private String googleId;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean enabled = true;
    @Builder.Default
    @Column(name = "ai_enabled", nullable = false, columnDefinition = "boolean default true")
    private boolean aiEnabled = true;
    @Column(length = 500) private String disabledReason;
    private java.time.Instant disabledAt;
    private java.time.Instant lastLoginAt;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "bigint default 0")
    private Long sessionVersion = 0L;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean emailVerified = false;
    @Builder.Default
    @Column(nullable=false, columnDefinition="boolean default false")
    private boolean registrationPending = false;

    @Column(unique = true, length = 64)
    private String passwordResetHash;
    private java.time.Instant passwordResetExpiresAt;
    private java.time.Instant passwordResetRequestedAt;
    @Column(length=36) private String passwordResetNonce;
    @Builder.Default private Integer passwordResetAttempts = 0;
    private java.time.Instant passwordResetBlockedUntil;
    @Column(unique = true, length = 64)
    private String emailVerificationHash;
    private java.time.Instant emailVerificationExpiresAt;
    private java.time.Instant emailVerificationRequestedAt;
    @Column(length=36) private String emailVerificationNonce;
    @Builder.Default private Integer emailVerificationAttempts = 0;
    private java.time.Instant emailVerificationBlockedUntil;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
