package com.luyenladau.domain.admin.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "ai_policy_settings") @Getter @Setter
public class AiPolicySettings {
    @Id private Integer id = 1;
    @Column(nullable = false) private boolean enabled = true;
}
