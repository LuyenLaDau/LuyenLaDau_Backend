package com.luyenladau.domain.auth.repository;

import com.luyenladau.common.enums.Role;
import com.luyenladau.domain.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = com.luyenladau.common.enums.Role.ADMIN and u.enabled = true order by u.id")
    java.util.List<User> lockActiveAdministrators();

    @Query("select u from User u where (:keyword is null or lower(u.username) like lower(concat('%', :keyword, '%')) or lower(u.email) like lower(concat('%', :keyword, '%'))) and (:role is null or u.role = :role) and (:enabled is null or u.enabled = :enabled)")
    Page<User> searchAdminUsers(@Param("keyword") String keyword, @Param("role") Role role, @Param("enabled") Boolean enabled, Pageable pageable);
    long countByEnabled(boolean enabled);
    long countByRoleAndEnabled(Role role, boolean enabled);
    long countByEmailVerified(boolean emailVerified);
    long countByRegistrationPending(boolean pending);
    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);
    java.util.List<User> findAllByEmailIgnoreCase(String email);
    @Query("select u.id from User u where lower(u.email) = lower(:email)")
    java.util.List<Long> findIdsByEmailIgnoreCase(@Param("email") String email);
    java.util.List<User> findAllByGoogleId(String googleId);
    boolean existsByUsernameIgnoreCase(String username);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findLockedById(@Param("id") Long id);

    Optional<User> findByGoogleId(String googleId);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    // ── Admin search & filter ──

    Page<User> findByRole(Role role, Pageable pageable);

    @Query("SELECT u FROM User u WHERE " +
            "(LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<User> searchByKeyword(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT u FROM User u WHERE " +
            "(LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))) " +
            "AND u.role = :role")
    Page<User> searchByKeywordAndRole(@Param("keyword") String keyword, @Param("role") Role role, Pageable pageable);
}

