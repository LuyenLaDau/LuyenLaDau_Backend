package com.luyenladau.domain.admin.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.domain.admin.service.AiPolicyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
public class AiPolicyController {
    private final AiPolicyService policy;
    public record Update(@NotNull Boolean enabled, @Size(max=128) String currentPassword, @Size(max=8192) String googleIdToken) {}

    @GetMapping("/admin/ai/access") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AiPolicyService.SystemAccess> system() {
        return ApiResponse.<AiPolicyService.SystemAccess>builder().result(policy.systemAccess()).build();
    }
    @PutMapping("/admin/ai/access") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AiPolicyService.SystemAccess> updateSystem(@Valid @RequestBody Update request) {
        return ApiResponse.<AiPolicyService.SystemAccess>builder().result(policy.setSystemEnabled(request.enabled(), request.currentPassword(), request.googleIdToken())).build();
    }
    @PutMapping("/admin/users/{id}/ai-access") @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> updateUser(@PathVariable Long id, @Valid @RequestBody Update request) {
        policy.setUserEnabled(id, request.enabled(), request.currentPassword(), request.googleIdToken());
        return ApiResponse.<Void>builder().build();
    }
    @GetMapping("/account/ai-access")
    public ApiResponse<AiPolicyService.Access> current() {
        return ApiResponse.<AiPolicyService.Access>builder().result(policy.currentAccess()).build();
    }
}
