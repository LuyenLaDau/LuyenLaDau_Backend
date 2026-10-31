package com.luyenladau.domain.auth.service;

import com.luyenladau.common.dto.resposne.auth.AdminUserResponse;
import com.luyenladau.common.enums.Role;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserService {

    private final UserRepository userRepository;
    private final com.luyenladau.domain.auth.repository.AccountEmailJobRepository accountEmailJobs;
    private final RefreshTokenService refreshTokenService;
    private final SubmissionRepository submissionRepository;
    private final com.luyenladau.domain.interview.repository.SessionMessageRepository messages;
    private final com.luyenladau.domain.interview.repository.SessionFeedbackRepository feedbacks;
    private final com.luyenladau.domain.interview.repository.InterviewSessionRepository interviews;
    private final com.luyenladau.domain.evaluation.repository.CvEvaluationRepository evaluations;

    /**
     * Get paginated list of users with optional keyword search and role filter.
     *
     * @param keyword  search term (matches username or email, case-insensitive)
     * @param role     filter by role (null = all roles)
     * @param page     zero-based page number
     * @param size     page size
     */
    public Page<AdminUserResponse> getUsers(String keyword, String role, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        boolean hasKeyword = keyword != null && !keyword.isBlank();
        boolean hasRole = role != null && !role.isBlank();

        Page<User> users;

        if (hasKeyword && hasRole) {
            Role roleEnum = Role.valueOf(role.toUpperCase());
            users = userRepository.searchByKeywordAndRole(keyword.trim(), roleEnum, pageable);
        } else if (hasKeyword) {
            users = userRepository.searchByKeyword(keyword.trim(), pageable);
        } else if (hasRole) {
            Role roleEnum = Role.valueOf(role.toUpperCase());
            users = userRepository.findByRole(roleEnum, pageable);
        } else {
            users = userRepository.findAll(pageable);
        }

        return users.map(this::toAdminUserResponse);
    }

    /**
     * Get a single user by ID.
     */
    public AdminUserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        return toAdminUserResponse(user);
    }

    /**
     * Update a user's role. Admin cannot change their own role.
     *
     * @param targetUserId  the user whose role is being changed
     * @param newRole       the new role string ("USER" or "ADMIN")
     * @param currentEmail  email of the admin performing the action (from JWT)
     */
    @Transactional
    public AdminUserResponse updateUserRole(Long targetUserId, String newRole, String currentEmail) {
        User currentUser = userRepository.findByEmail(currentEmail)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (currentUser.getId().equals(targetUserId)) {
            throw new AppException(ErrorCode.CANNOT_CHANGE_OWN_ROLE);
        }

        User targetUser = userRepository.findLockedById(targetUserId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        Role roleEnum = Role.valueOf(newRole.toUpperCase());
        targetUser.setRole(roleEnum);
        targetUser = userRepository.save(targetUser);

        log.info("Admin {} changed role of user {} (id={}) to {}",
                currentEmail, targetUser.getEmail(), targetUserId, newRole);

        return toAdminUserResponse(targetUser);
    }

    /**
     * Delete a user. Admin cannot delete themselves.
     *
     * @param targetUserId  the user to delete
     * @param currentEmail  email of the admin performing the action (from JWT)
     */
    @Transactional
    public void deleteUser(Long targetUserId, String currentEmail) {
        User currentUser = userRepository.findByEmail(currentEmail)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        if (currentUser.getId().equals(targetUserId)) {
            throw new AppException(ErrorCode.CANNOT_DELETE_SELF);
        }

        User targetUser = userRepository.findLockedById(targetUserId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        // Clean up related data before deleting user
        accountEmailJobs.deleteByUserId(targetUserId);
        refreshTokenService.deleteByUser(targetUser);
        submissionRepository.deleteByUserId(targetUserId);
        messages.deleteBySessionUserId(targetUserId);
        feedbacks.deleteBySessionUserId(targetUserId);
        interviews.deleteByUserId(targetUserId);
        evaluations.deleteByUserId(targetUserId);

        userRepository.delete(targetUser);

        log.info("Admin {} deleted user {} (id={})",
                currentEmail, targetUser.getEmail(), targetUserId);
    }

    // ── Mapper ──

    private AdminUserResponse toAdminUserResponse(User user) {
        return AdminUserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole().name())
                .authProvider(user.getAuthProvider().name())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
