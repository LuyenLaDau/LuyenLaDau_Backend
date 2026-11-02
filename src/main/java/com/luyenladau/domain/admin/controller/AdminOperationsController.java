package com.luyenladau.domain.admin.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.admin.repository.AdminAuditRepository;
import com.luyenladau.domain.admin.entity.AdminAuditEvent;
import com.luyenladau.domain.admin.service.AdminOperationsService;
import com.luyenladau.domain.auth.entity.AccountEmailJob;
import com.luyenladau.domain.auth.repository.AccountEmailJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.*;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import java.time.Instant;

@RestController @RequestMapping("/admin") @PreAuthorize("hasRole('ADMIN')") @RequiredArgsConstructor
public class AdminOperationsController {
    private final AdminAuditRepository audit;
    private final AccountEmailJobRepository mail;
    private final AdminOperationsService operations;
    private final com.luyenladau.domain.admin.service.AdminServicesService services;

    private Pageable page(int page, int size) {
        if (page < 0 || size < 1 || size > 48) throw new AppException(ErrorCode.INVALID_REQUEST);
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
    }
    @GetMapping("/overview")
    public ApiResponse<AdminOperationsService.Overview> overview() { return ApiResponse.<AdminOperationsService.Overview>builder().result(operations.overview()).build(); }
    @GetMapping("/services")
    public ApiResponse<com.luyenladau.domain.admin.service.AdminServicesService.Services> services() {
        return ApiResponse.<com.luyenladau.domain.admin.service.AdminServicesService.Services>builder().result(services.status()).build();
    }

    @GetMapping("/audit")
    public ApiResponse<Page<AdminAuditEvent>> audit(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size,
            @RequestParam(required = false) Long actorId, @RequestParam(required = false) String targetType, @RequestParam(required = false) String action) {
        if ((targetType != null && targetType.length() > 40) || (action != null && action.length() > 80)) throw new AppException(ErrorCode.INVALID_REQUEST);
        var pageable = page(page, size);
        return ApiResponse.<Page<AdminAuditEvent>>builder().result(audit.search(actorId, targetType == null || targetType.isBlank() ? null : targetType,
                action == null || action.isBlank() ? null : action, PageRequest.of(pageable.getPageNumber(), size, Sort.by(Sort.Direction.DESC, "createdAt", "id")))).build();
    }
    public record MailJob(Long id, String email, String purpose, int attempts, boolean failed, Instant nextAttemptAt, String lastFailure) {}
    @GetMapping("/mail-jobs") @Transactional(readOnly = true)
    public ApiResponse<Page<MailJob>> mailJobs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return ApiResponse.<Page<MailJob>>builder().result(mail.findAll(page(page, size)).map(job -> new MailJob(job.getId(), job.getUser().getEmail(),
                job.getPurpose().name(), job.getAttempts(), job.isFailed(), job.getNextAttemptAt(), job.getLastFailure()))).build();
    }
    public record Confirmation(@jakarta.validation.constraints.Size(max = 128) String currentPassword,
            @jakarta.validation.constraints.Size(max = 8192) String googleIdToken) {}
    @PostMapping("/mail-jobs/{id}/retry")
    public ApiResponse<Void> retry(@PathVariable Long id, @Valid @RequestBody Confirmation request) {
        operations.retryMail(id, request.currentPassword(), request.googleIdToken());
        return ApiResponse.<Void>builder().message("Đã đưa thư vào hàng đợi. Người dùng sẽ nhận mã OTP mới khi gửi thành công.").build();
    }
}
