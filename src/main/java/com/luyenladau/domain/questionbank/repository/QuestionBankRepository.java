package com.luyenladau.domain.questionbank.repository;

import com.luyenladau.domain.questionbank.entity.QuestionBank;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuestionBankRepository extends JpaRepository<QuestionBank, UUID> {
    boolean existsByFingerprint(String fingerprint);
    boolean existsByFingerprintAndIdNot(String fingerprint, UUID id);
    boolean existsByQuestionIgnoreCase(String question);
    boolean existsByQuestionIgnoreCaseAndIdNot(String question, UUID id);

    Page<QuestionBank> findByCategory(String category, Pageable pageable);

    Page<QuestionBank> findByLevel(String level, Pageable pageable);

    Page<QuestionBank> findByCategoryAndLevel(String category, String level, Pageable pageable);

    @Query(value = "SELECT * FROM question_bank q WHERE " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.category) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))",
            countQuery = "SELECT COUNT(*) FROM question_bank q WHERE " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.category) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))",
            nativeQuery = true)
    Page<QuestionBank> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    @Query(value = "SELECT * FROM question_bank q WHERE " +
            "(CAST(:category AS text) IS NULL OR q.category = CAST(:category AS text)) AND " +
            "(CAST(:level AS text) IS NULL OR q.level = CAST(:level AS text)) AND " +
            "(CAST(:domain AS text) IS NULL OR q.domain = CAST(:domain AS text)) AND " +
            "(CAST(:keyword AS text) IS NULL OR " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))",
            countQuery = "SELECT COUNT(*) FROM question_bank q WHERE " +
            "(CAST(:category AS text) IS NULL OR q.category = CAST(:category AS text)) AND " +
            "(CAST(:level AS text) IS NULL OR q.level = CAST(:level AS text)) AND " +
            "(CAST(:domain AS text) IS NULL OR q.domain = CAST(:domain AS text)) AND " +
            "(CAST(:keyword AS text) IS NULL OR " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))",
            nativeQuery = true)
    Page<QuestionBank> findWithFilters(
            @Param("category") String category,
            @Param("level") String level,
            @Param("domain") String domain,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query(value = "SELECT * FROM question_bank q WHERE q.status = 'PUBLISHED' AND " +
            "(CAST(:category AS text) IS NULL OR q.category = CAST(:category AS text)) AND " +
            "(CAST(:level AS text) IS NULL OR q.level = CAST(:level AS text)) AND " +
            "(CAST(:domain AS text) IS NULL OR q.domain = CAST(:domain AS text)) AND " +
            "(CAST(:keyword AS text) IS NULL OR " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))",
            countQuery = "SELECT COUNT(*) FROM question_bank q WHERE q.status = 'PUBLISHED' AND " +
            "(CAST(:category AS text) IS NULL OR q.category = CAST(:category AS text)) AND " +
            "(CAST(:level AS text) IS NULL OR q.level = CAST(:level AS text)) AND " +
            "(CAST(:domain AS text) IS NULL OR q.domain = CAST(:domain AS text)) AND " +
            "(CAST(:keyword AS text) IS NULL OR " +
            "LOWER(q.question) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) OR " +
            "LOWER(q.answer) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))",
            nativeQuery = true)
    Page<QuestionBank> findPublishedWithFilters(
            @Param("category") String category,
            @Param("level") String level,
            @Param("domain") String domain,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query("SELECT DISTINCT q.category FROM QuestionBank q ORDER BY q.category")
    List<String> findDistinctCategories();

    @Query("SELECT DISTINCT q.level FROM QuestionBank q ORDER BY q.level")
    List<String> findDistinctLevels();

    @Query("SELECT DISTINCT q.domain FROM QuestionBank q WHERE q.domain IS NOT NULL ORDER BY q.domain")
    List<String> findDistinctDomains();
    @Query("select distinct q.category from QuestionBank q where q.status = com.luyenladau.common.enums.ContentStatus.PUBLISHED order by q.category")
    List<String> findPublishedDistinctCategories();
    @Query("select distinct q.level from QuestionBank q where q.status = com.luyenladau.common.enums.ContentStatus.PUBLISHED order by q.level")
    List<String> findPublishedDistinctLevels();
    @Query("select distinct q.domain from QuestionBank q where q.status = com.luyenladau.common.enums.ContentStatus.PUBLISHED and q.domain is not null order by q.domain")
    List<String> findPublishedDistinctDomains();
}
