package com.luyenladau.domain.interview.entity;

import com.luyenladau.domain.interview.enums.SeniorityLevel;
import com.luyenladau.domain.interview.enums.SessionStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "interview_sessions")
public class InterviewSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(unique = true)
    private UUID startRequestId;
    // A retry is a separate attempt; the source and its feedback stay immutable.
    private UUID retryOfSessionId;
    @Builder.Default
    private String interviewMode = "chat";

    @Column(name = "owner_user_id")
    private Long userId;
    @Column(name = "owner_guest_id")
    private UUID guestId;
    @Column(name = "trial_status", nullable = false, length = 16)
    @Builder.Default
    private String trialStatus = "SUCCEEDED";
    @Column(name = "trial_input_hash", length = 64)
    private String trialInputHash;
    @Column(name = "trial_updated_at", nullable = false)
    @Builder.Default
    private Instant trialUpdatedAt = Instant.now();

    // Preserve legacy rows without guessing which account owned their random UUID.
    @Column(name = "user_id")
    private UUID legacyUserId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_interview_owner"))
    private com.luyenladau.domain.auth.entity.User owner;

    @Column(name = "cv_markdown", columnDefinition = "TEXT")
    private String cvMarkdown;

    @Builder.Default
    private Integer durationMinutes = 15;
    @Builder.Default
    private String language = "vi";
    @Builder.Default
    private Boolean strictMode = false;
    @Builder.Default
    private Boolean lastQuestionAsked = false;
    private UUID pendingTurnId;
    private Instant pendingTurnAt;

    public Instant deadline() {
        return startedAt.plusSeconds((durationMinutes != null ? durationMinutes : 15) * 60L);
    }

    // Personas are shared catalog entries; saving a session must not persist or merge them.
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;

    @Column(name = "cv_id")
    private UUID cvId;

    @Column(name = "jd_id")
    private UUID jdId;

    @Column(name = "target_role", length = 100)
    private String targetRole;

    @Column(name = "job_description", columnDefinition = "TEXT")
    private String jobDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "seniority_level", length = 20)
    @Builder.Default
    private SeniorityLevel seniorityLevel = SeniorityLevel.FRESHER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SessionStatus status = SessionStatus.IN_PROGRESS;

    @Builder.Default
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "ended_at")
    private Instant endedAt;
}
