package com.luyenladau.domain.admin.repository;

import com.luyenladau.domain.admin.entity.AdminAuditEvent;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface AdminAuditRepository extends JpaRepository<AdminAuditEvent, UUID> {
    @Query("select e from AdminAuditEvent e where (:actorId is null or e.actorId = :actorId) and (:targetType is null or e.targetType = :targetType) and (:action is null or e.action = :action)")
    Page<AdminAuditEvent> search(@Param("actorId") Long actorId, @Param("targetType") String targetType, @Param("action") String action, Pageable pageable);
}
