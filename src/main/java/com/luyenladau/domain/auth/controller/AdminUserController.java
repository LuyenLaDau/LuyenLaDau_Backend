package com.luyenladau.domain.auth.controller;

import com.luyenladau.common.dto.request.auth.UpdateRoleRequest;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.dto.resposne.auth.AdminUserResponse;
import com.luyenladau.domain.auth.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    /**
     * GET /admin/users?keyword=...&role=...&page=0&size=10
     * Paginated list of users with optional search and role filter.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Page<AdminUserResponse> userPage = adminUserService.getUsers(keyword, role, page, size);

        Map<String, Object> result = new HashMap<>();
        result.put("content", userPage.getContent());
        result.put("totalElements", userPage.getTotalElements());
        result.put("totalPages", userPage.getTotalPages());
        result.put("currentPage", userPage.getNumber());
        result.put("pageSize", userPage.getSize());

        return ResponseEntity.ok(
                ApiResponse.<Map<String, Object>>builder()
                        .message("Users retrieved successfully")
                        .result(result)
                        .build()
        );
    }

    /**
     * GET /admin/users/{id}
     * Get a single user's details.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminUserResponse>> getUserById(@PathVariable Long id) {
        AdminUserResponse user = adminUserService.getUserById(id);
        return ResponseEntity.ok(
                ApiResponse.<AdminUserResponse>builder()
                        .message("User retrieved successfully")
                        .result(user)
                        .build()
        );
    }

    /**
     * PUT /admin/users/{id}/role
     * Update a user's role (USER ↔ ADMIN).
     */
    @PutMapping("/{id}/role")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateUserRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRoleRequest request,
            Authentication authentication) {

        AdminUserResponse user = adminUserService.updateUserRole(id, request.getRole(), authentication.getName());
        return ResponseEntity.ok(
                ApiResponse.<AdminUserResponse>builder()
                        .message("User role updated successfully")
                        .result(user)
                        .build()
        );
    }

    /**
     * DELETE /admin/users/{id}
     * Delete a user account.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(
            @PathVariable Long id,
            Authentication authentication) {

        adminUserService.deleteUser(id, authentication.getName());
        return ResponseEntity.ok(
                ApiResponse.<Void>builder()
                        .message("User deleted successfully")
                        .build()
        );
    }
}
