package com.luyenladau.domain.questionbank.repository;

import com.luyenladau.domain.questionbank.entity.SavedQuestion;
import com.luyenladau.domain.questionbank.entity.SavedQuestion.StudyStatus;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface SavedQuestionRepository extends JpaRepository<SavedQuestion, UUID> {
    Optional<SavedQuestion> findByUserIdAndQuestionId(Long userId, UUID questionId);

    @Query(value = """
        select s from SavedQuestion s join fetch s.question q where s.user.id = :userId
        and q.status <> com.luyenladau.common.enums.ContentStatus.DRAFT
        and (:category = '' or q.category = :category) and (:level = '' or q.level = :level)
        and (:status is null or s.studyStatus = :status)
        and (lower(q.question) like lower(concat('%', :keyword, '%'))
          or lower(q.answer) like lower(concat('%', :keyword, '%'))
          or lower(s.notes) like lower(concat('%', :keyword, '%')))
        """, countQuery = """
        select count(s) from SavedQuestion s join s.question q where s.user.id = :userId
        and q.status <> com.luyenladau.common.enums.ContentStatus.DRAFT
        and (:category = '' or q.category = :category) and (:level = '' or q.level = :level)
        and (:status is null or s.studyStatus = :status)
        and (lower(q.question) like lower(concat('%', :keyword, '%'))
          or lower(q.answer) like lower(concat('%', :keyword, '%'))
          or lower(s.notes) like lower(concat('%', :keyword, '%')))
        """)
    Page<SavedQuestion> search(@Param("userId") Long userId, @Param("category") String category,
            @Param("level") String level, @Param("keyword") String keyword, @Param("status") StudyStatus status, Pageable pageable);

    @Query("select s.question.id from SavedQuestion s where s.user.id = :userId and s.question.id in :ids")
    List<UUID> savedIds(@Param("userId") Long userId, @Param("ids") List<UUID> ids);

    @Query("select s.studyStatus, count(s) from SavedQuestion s where s.user.id = :userId and s.question.status <> com.luyenladau.common.enums.ContentStatus.DRAFT group by s.studyStatus")
    List<Object[]> counts(@Param("userId") Long userId);
}
