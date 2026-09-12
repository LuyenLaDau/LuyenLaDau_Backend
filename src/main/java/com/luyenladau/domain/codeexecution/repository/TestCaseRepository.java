package com.luyenladau.domain.codeexecution.repository;

import com.luyenladau.domain.codeexecution.entity.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TestCaseRepository extends JpaRepository<TestCase, Long> {

    /** All test cases for a problem, ordered by orderIndex */
    List<TestCase> findByProblemIdOrderByOrderIndexAsc(Long problemId);

    /** Only visible test cases (shown in UI) */
    List<TestCase> findByProblemIdAndIsHiddenFalseOrderByOrderIndexAsc(Long problemId);
}
