package com.luyenladau.domain.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name = "admin_audit_events", indexes = @Index(name = "idx_admin_audit_created", columnList = "created_at"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AdminAuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(nullable = false) private Long actorId;
    @Column(nullable = false, length = 80) private String action;
    @Column(nullable = false, length = 40) private String targetType;
    @Column(nullable = false, length = 80) private String targetId;
    @Column(columnDefinition = "TEXT") private String beforeState;
    @Column(columnDefinition = "TEXT") private String afterState;
    @Column(name = "created_at", nullable = false) @Builder.Default private Instant createdAt = Instant.now();
}
