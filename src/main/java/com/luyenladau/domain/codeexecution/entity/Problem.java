package com.luyenladau.domain.codeexecution.entity;

import com.luyenladau.common.enums.Difficulty;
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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "problems", indexes = {
        @Index(name = "idx_problem_difficulty", columnList = "difficulty"),
        @Index(name = "idx_problem_category", columnList = "category")
})
public class Problem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
    @Enumerated(EnumType.STRING) @Builder.Default
    @Column(nullable = false, length = 20)
    @ColumnDefault("'PUBLISHED'")
    private com.luyenladau.common.enums.ContentStatus status = com.luyenladau.common.enums.ContentStatus.PUBLISHED;
    @Version @Builder.Default @Column(nullable = false) @ColumnDefault("0") private Long version = 0L;

    /** Display code like "#001" */
    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Difficulty difficulty;

    @Column(nullable = false, length = 100)
    private String category;

    /** Full problem description (supports markdown) */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    /**
     * Examples as JSON array:
     * [{"input":"...", "output":"...", "explanation":"..."}]
     */
    @Column(columnDefinition = "TEXT")
    private String examples;

    /**
     * Constraints as JSON array of strings:
     * ["2 <= nums.length <= 10^4", ...]
     */
    @Column(columnDefinition = "TEXT")
    private String constraints;

    /** Time limit in seconds for code execution */
    @Column(name = "time_limit_seconds")
    @Builder.Default
    private Integer timeLimitSeconds = 10;

    /**
     * Boilerplate/starter code per language as JSON:
     * {"python": {"label":"Python 3","filename":"solution.py","monacoLanguage":"python","code":"..."},
     *  "java": {...}, "cpp": {...}, "javascript": {...}}
     */
    @Column(name = "boilerplate_code", columnDefinition = "TEXT")
    private String boilerplateCode;

    /** Acceptance rate display string, e.g. "49.8%" */
    @Column(name = "accepted_rate", length = 20)
    private String acceptedRate;

    /** Time limit display string, e.g. "30 mins" */
    @Column(name = "time_limit_display", length = 20)
    private String timeLimitDisplay;

    /** Test cases associated with this problem */
    @OneToMany(mappedBy = "problem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    @Builder.Default
    private List<TestCase> testCases = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
