package com.luyenladau.domain.questionbank.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "question_bank")
public class QuestionBank {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(unique = true, length = 64) private String fingerprint;
    @Enumerated(EnumType.STRING) @Builder.Default
    @Column(nullable = false, length = 20)
    @ColumnDefault("'PUBLISHED'")
    private com.luyenladau.common.enums.ContentStatus status = com.luyenladau.common.enums.ContentStatus.PUBLISHED;
    @Version @Builder.Default @Column(nullable = false) @ColumnDefault("0") private Long version = 0L;

    @Column(nullable = false, length = 100)
    private String category;

    @Column(length = 100)
    private String domain;

    @Column(nullable = false, length = 30)
    private String level;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    /**
     * Stored as comma-separated values in a TEXT column.
     * Converted to/from List<String> via JPA AttributeConverter.
     */
    @Convert(converter = StringListConverter.class)
    @Column(name = "target_roles", columnDefinition = "TEXT")
    @Builder.Default
    private List<String> targetRoles = new ArrayList<>();

    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "TEXT")
    @Builder.Default
    private List<String> skills = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
