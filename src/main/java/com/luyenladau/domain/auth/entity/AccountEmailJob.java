package com.luyenladau.domain.auth.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="account_email_jobs", uniqueConstraints=@UniqueConstraint(columnNames={"user_id", "purpose"}))
@Getter @Setter @NoArgsConstructor
public class AccountEmailJob {
    public enum Purpose { RESET_PASSWORD, VERIFY_EMAIL }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id", nullable=false) private User user;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private Purpose purpose;
    private int attempts;
    private Instant nextAttemptAt;
    private boolean failed;
    @Column(length = 80) private String lastFailure;
    @Column(length=36) private String revision;
    private Instant dispatchedUntil;
}
