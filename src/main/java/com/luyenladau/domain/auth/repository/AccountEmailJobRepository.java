package com.luyenladau.domain.auth.repository;

import com.luyenladau.domain.auth.entity.AccountEmailJob;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface AccountEmailJobRepository extends JpaRepository<AccountEmailJob, Long> {
    long countByFailed(boolean failed);
    Optional<AccountEmailJob> findByUserIdAndPurpose(Long userId, AccountEmailJob.Purpose purpose);
    @Query("select j.id from AccountEmailJob j where j.failed = false and j.nextAttemptAt <= :now and (j.dispatchedUntil is null or j.dispatchedUntil <= :now) order by j.nextAttemptAt, j.id")
    List<Long> readyIds(@Param("now") Instant now, Pageable pageable);
    @Query("select j.user.id from AccountEmailJob j where j.id = :id") Optional<Long> ownerId(@Param("id") Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select j from AccountEmailJob j where j.id = :id")
    Optional<AccountEmailJob> findLockedById(@Param("id") Long id);
    @Modifying void deleteByUserId(Long userId);
    @Modifying void deleteByUserIdAndPurpose(Long userId, AccountEmailJob.Purpose purpose);
}
