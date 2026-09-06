package com.luyenladau.domain.codeexecution.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "test_cases", indexes = {
        @Index(name = "idx_tc_problem_id", columnList = "problem_id")
})
public class TestCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    /** Standard input to feed to the program */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String input;

    /** Expected stdout output (trimmed for comparison) */
    @Column(name = "expected_output", nullable = false, columnDefinition = "TEXT")
    private String expectedOutput;

    /**
     * Hidden test cases are only used during "Submit" judging.
     * Visible test cases are shown to the user in the UI.
     */
    @Column(name = "is_hidden")
    @Builder.Default
    private Boolean isHidden = false;

    /** Order for display (visible tests shown first, in order) */
    @Column(name = "order_index")
    @Builder.Default
    private Integer orderIndex = 0;
}
