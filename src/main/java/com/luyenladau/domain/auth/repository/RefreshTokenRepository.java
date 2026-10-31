package com.luyenladau.domain.auth.repository;

import com.luyenladau.domain.auth.entity.RefreshToken;
import com.luyenladau.domain.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByToken(String token);

    @org.springframework.data.jpa.repository.Query("select r.user.id from RefreshToken r where r.token = :token")
    Optional<Long> findOwnerId(@org.springframework.data.repository.query.Param("token") String token);

    @Modifying
    void deleteByUser(User user);

    @Modifying
    void deleteByToken(String token);
}
