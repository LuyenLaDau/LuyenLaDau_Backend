package com.luyenladau.domain.admin.repository;

import com.luyenladau.domain.admin.entity.AiPolicySettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

public interface AiPolicyRepository extends JpaRepository<AiPolicySettings, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select settings from AiPolicySettings settings where settings.id = 1")
    Optional<AiPolicySettings> lockSettings();
}
