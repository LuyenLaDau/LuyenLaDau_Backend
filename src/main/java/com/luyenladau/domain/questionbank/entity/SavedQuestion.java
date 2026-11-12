package com.luyenladau.domain.questionbank.entity;

import com.luyenladau.domain.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name = "saved_questions", uniqueConstraints = @UniqueConstraint(name = "uq_saved_question_owner", columnNames = {"user_id", "question_id"}),
        indexes = @Index(name = "idx_saved_questions_user_updated", columnList = "user_id,updated_at"))
@Getter @Setter @NoArgsConstructor
public class SavedQuestion {
    public enum StudyStatus { TO_REVIEW, REVIEWING, MASTERED }
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "question_id", nullable = false) private QuestionBank question;
    @Column(nullable = false, length = 4000) private String notes = "";
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private StudyStatus studyStatus = StudyStatus.TO_REVIEW;
    @Version private Long version;
    @CreationTimestamp @Column(name = "saved_at", nullable = false, updatable = false) private LocalDateTime savedAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt;
}
