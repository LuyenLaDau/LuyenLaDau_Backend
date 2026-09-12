package com.luyenladau.domain.codeexecution.entity;

import com.luyenladau.common.enums.SubmissionStatus;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.common.enums.Verdict;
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
@Table(name = "submissions", indexes = {
        @Index(name = "idx_submission_user_id", columnList = "user_id"),
        @Index(name = "idx_submission_status", columnList = "status"),
        @Index(name = "idx_submission_created_at", columnList = "created_at")
})
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    /**
     * Reference to the user who submitted the code.
     * Nullable for anonymous/guest submissions if needed.
     */
    @Column(name = "user_id")
    private Long userId;

    /**
     * Reference to the problem this submission is for.
     * Null for free-run sandbox submissions (not tied to a problem).
     */
    @Column(name = "problem_id")
    private Long problemId;

    /**
     * Judge verdict (only set for problem submissions, not sandbox runs).
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Verdict verdict;

    /**
     * Per-test-case results as JSON array:
     * [{"testCaseId":1, "passed":true, "input":"...", "expectedOutput":"...", "actualOutput":"...", "executionTimeMs":12}]
     * Only populated for problem submissions.
     */
    @Column(name = "test_results", columnDefinition = "TEXT")
    private String testResults;

    /**
     * Number of test cases passed (for quick display).
     */
    @Column(name = "tests_passed")
    private Integer testsPassed;

    /**
     * Total number of test cases (for quick display).
     */
    @Column(name = "total_tests")
    private Integer totalTests;

    /**
     * Programming language used for this submission.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupportedLanguage language;

    /**
     * The source code submitted by the user.
     * Using TEXT type for large code blocks.
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String code;

    /**
     * Standard input to feed to the program.
     */
    @Column(columnDefinition = "TEXT")
    private String stdin;

    /**
     * Time limit in seconds for execution.
     * Default is 10 seconds.
     */
    @Column(name = "time_limit_seconds")
    @Builder.Default
    private Integer timeLimitSeconds = 10;

    /**
     * Current status of the submission.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SubmissionStatus status = SubmissionStatus.PENDING;

    // ── Execution Results ──────────────────────────────────────────

    /**
     * Standard output produced by the program.
     */
    @Column(columnDefinition = "TEXT")
    private String stdout;

    /**
     * Standard error output produced by the program.
     */
    @Column(columnDefinition = "TEXT")
    private String stderr;

    /**
     * Exit code returned by the process (0 = success).
     */
    @Column(name = "exit_code")
    private Integer exitCode;

    /**
     * Actual execution time in milliseconds.
     */
    @Column(name = "execution_time_ms")
    private Long executionTimeMs;

    /**
     * Error message if execution failed (e.g., container error, timeout).
     */
    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    // ── Audit Fields ───────────────────────────────────────────────

    /**
     * IP address of the submitter for audit/rate-limiting.
     */
    @Column(name = "client_ip", length = 45)
    private String clientIp;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
