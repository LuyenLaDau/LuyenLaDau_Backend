package com.luyenladau.config;

import com.luyenladau.common.exception.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import java.util.*;
import java.time.Duration;

@Configuration
public class AccountRateLimitConfig implements WebMvcConfigurer {
    private final RedisRateLimiter limits;
    private final Duration window;
    private final int authRequests;
    private final int mailRequests;
    public AccountRateLimitConfig(RedisRateLimiter limits,
            @Value("${app.rate-limit.window:5m}") Duration window,
            @Value("${app.rate-limit.auth-requests:40}") int authRequests,
            @Value("${app.rate-limit.mail-requests:10}") int mailRequests) {
        if (window.toMillis() < 1 || authRequests < 1 || mailRequests < 1) throw new IllegalArgumentException("Invalid account rate limits");
        this.limits = limits; this.window = window; this.authRequests = authRequests; this.mailRequests = mailRequests;
    }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!Set.of("POST", "DELETE", "PUT").contains(request.getMethod())) return true;
                String path = request.getRequestURI().substring(request.getContextPath().length());
                boolean mail = path.endsWith("forgot-password") || path.endsWith("/verification-code") || path.endsWith("/verification") || path.endsWith("/setup");
                if (!path.startsWith("/admin/users/") && !path.startsWith("/admin/mail-jobs/") && !mail && !Set.of("/auth/login", "/auth/register", "/auth/google", "/auth/reset-password", "/auth/verify-email",
                        "/account/password", "/account/google", "/account/logout-all").contains(path)) return true;
                try {
                    // Servlet remoteAddr only: never trust arbitrary X-Forwarded-For headers.
                    long retry = limits.check(mail ? "mail" : "auth", request.getRemoteAddr(), mail ? mailRequests : authRequests, window);
                    if (retry > 0) {
                        response.setHeader("Retry-After", String.valueOf(Math.max(1, (retry + 999) / 1000)));
                        throw new AppException(ErrorCode.AUTH_RATE_LIMITED);
                    }
                } catch (AppException error) {
                    if (error.getErrorCode() == ErrorCode.RATE_LIMIT_UNAVAILABLE) response.setHeader("Retry-After", "5");
                    throw error;
                }
                return true;
            }
        }).addPathPatterns("/auth/**", "/account/**", "/admin/users/**", "/admin/mail-jobs/**");
    }
}
