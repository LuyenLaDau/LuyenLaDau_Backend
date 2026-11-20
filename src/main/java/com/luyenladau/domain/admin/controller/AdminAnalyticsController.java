package com.luyenladau.domain.admin.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.domain.admin.service.AdminAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/analytics")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAnalyticsController {
    private final AdminAnalyticsService analytics;

    @GetMapping
    public ApiResponse<AdminAnalyticsService.Analytics> analytics(@RequestParam(defaultValue = "30") int days) {
        return ApiResponse.<AdminAnalyticsService.Analytics>builder().result(analytics.analytics(days)).build();
    }
}
