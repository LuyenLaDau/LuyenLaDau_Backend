package com.luyenladau.domain.auth.repository;

import com.luyenladau.common.enums.Role;
import com.luyenladau.domain.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = com.luyenladau.common.enums.Role.ADMIN and u.enabled = true order by u.id")
    java.util.List<User> lockActiveAdministrators();

    default Page<User> searchAdminUsers(String keyword, Role role, Boolean enabled, Pageable pageable) {
        // Omit absent filters instead of passing NULL through LOWER/CONCAT. The
        // latter can be bound as bytea in PostgreSQL, including the count query.
        return findAll((root, query, criteria) -> {
            List<Predicate> filters = new ArrayList<>();
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                filters.add(criteria.or(criteria.like(criteria.lower(root.get("username")), pattern),
                        criteria.like(criteria.lower(root.get("email")), pattern)));
            }
            if (role != null) filters.add(criteria.equal(root.get("role"), role));
            if (enabled != null) filters.add(criteria.equal(root.get("enabled"), enabled));
            return criteria.and(filters.toArray(Predicate[]::new));
        }, pageable);
    }
    long countByEnabled(boolean enabled);
    long countByRoleAndEnabled(Role role, boolean enabled);
    boolean existsByRole(Role role);
    long countByEmailVerified(boolean emailVerified);
    long countByRegistrationPending(boolean pending);
    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);
    java.util.List<User> findAllByEmailIgnoreCase(String email);
    java.util.List<User> findAllByUsernameIgnoreCase(String username);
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

