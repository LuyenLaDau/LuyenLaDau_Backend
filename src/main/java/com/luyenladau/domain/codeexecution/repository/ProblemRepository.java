package com.luyenladau.domain.codeexecution.repository;

import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.domain.codeexecution.entity.Problem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ProblemRepository extends JpaRepository<Problem, Long> {

    Optional<Problem> findByCode(String code);

    long countByDeletedAtIsNull();

    @Query(value = "SELECT nextval('problem_code_seq')", nativeQuery = true)
    long nextCodeNumber();

    Page<Problem> findByDifficulty(Difficulty difficulty, Pageable pageable);

    Page<Problem> findByCategory(String category, Pageable pageable);

    @Query(value = "SELECT * FROM problems p WHERE p.deleted_at IS NULL AND " +
           "(CAST(:difficulty AS text) IS NULL OR p.difficulty = CAST(:difficulty AS text)) AND " +
           "(CAST(:category AS text) IS NULL OR p.category = CAST(:category AS text)) AND " +
           "(CAST(:search AS text) IS NULL OR LOWER(p.title) LIKE LOWER(CONCAT('%', CAST(:search AS text), '%')))",
           countQuery = "SELECT COUNT(*) FROM problems p WHERE p.deleted_at IS NULL AND " +
           "(CAST(:difficulty AS text) IS NULL OR p.difficulty = CAST(:difficulty AS text)) AND " +
           "(CAST(:category AS text) IS NULL OR p.category = CAST(:category AS text)) AND " +
           "(CAST(:search AS text) IS NULL OR LOWER(p.title) LIKE LOWER(CONCAT('%', CAST(:search AS text), '%')))",
           nativeQuery = true)
    Page<Problem> findWithFilters(
            @Param("difficulty") String difficulty,
            @Param("category") String category,
            @Param("search") String search,
            Pageable pageable
    );

    @Query(value = "SELECT * FROM problems p WHERE p.deleted_at IS NULL AND p.status = 'PUBLISHED' AND " +
           "(CAST(:difficulty AS text) IS NULL OR p.difficulty = CAST(:difficulty AS text)) AND " +
           "(CAST(:category AS text) IS NULL OR p.category = CAST(:category AS text)) AND " +
           "(CAST(:search AS text) IS NULL OR LOWER(p.title) LIKE LOWER(CONCAT('%', CAST(:search AS text), '%')))",
           countQuery = "SELECT COUNT(*) FROM problems p WHERE p.deleted_at IS NULL AND p.status = 'PUBLISHED' AND " +
           "(CAST(:difficulty AS text) IS NULL OR p.difficulty = CAST(:difficulty AS text)) AND " +
           "(CAST(:category AS text) IS NULL OR p.category = CAST(:category AS text)) AND " +
           "(CAST(:search AS text) IS NULL OR LOWER(p.title) LIKE LOWER(CONCAT('%', CAST(:search AS text), '%')))",
           nativeQuery = true)
    Page<Problem> findPublishedWithFilters(
            @Param("difficulty") String difficulty,
            @Param("category") String category,
            @Param("search") String search,
            Pageable pageable
    );
}
