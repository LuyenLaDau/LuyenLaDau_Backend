package com.luyenladau.domain.evaluation.entity;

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
@Table(name = "cv_evaluations")
public class CvEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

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
    @Column(name = "user_id")
    private UUID legacyUserId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_cv_evaluation_owner"))
    private com.luyenladau.domain.auth.entity.User owner;
    @Column(unique = true)
    private UUID requestId;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARBINARY)
    @Column(columnDefinition = "bytea")
    private byte[] fileContent;

    @Column(name = "candidate_name", length = 150)
    private String candidateName;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "file_size", length = 50)
    private String fileSize;

    @Column(name = "target_role", length = 150)
    private String targetRole;

    @Column(name = "job_description", columnDefinition = "TEXT")
    private String jobDescription;

    @Column(name = "total_score")
    private Double totalScore;

    @Column(name = "hard_skill_score")
    private Double hardSkillScore;

    @Column(name = "experience_score")
    private Double experienceScore;

    @Column(name = "ats_score")
    private Double atsScore;

    @Column(name = "verdict", length = 50)
    private String verdict;

    @Column(name = "verdict_note", columnDefinition = "TEXT")
    private String verdictNote;

    @Column(name = "rubrics_json", columnDefinition = "TEXT")
    private String rubricsJson;

    @Column(name = "cv_structured_json", columnDefinition = "TEXT")
    private String cvStructuredJson;

    @Column(name = "annotations_json", columnDefinition = "TEXT")
    private String annotationsJson;

    @Column(name = "file_url", length = 1000)
    private String fileUrl;

    @Builder.Default
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
