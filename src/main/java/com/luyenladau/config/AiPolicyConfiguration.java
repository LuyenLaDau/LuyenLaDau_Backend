package com.luyenladau.config;

import com.luyenladau.domain.admin.service.AiPolicyService;
import org.springframework.context.annotation.*;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import jakarta.servlet.http.*;

@Configuration
public class AiPolicyConfiguration {
    public static boolean requiresAi(String method, String path) {
        path = path.replaceFirst("^/api/", "/");
        if (method.equals("GET")) return path.matches("/interviews/(?:[^/]+/)?ai-access") || path.equals("/evaluations/cv/presign-upload");
        return method.equals("POST") && (path.matches("/evaluations/(?:scenario-a|scenario-b|cv/rate)")
                || path.matches("/interviews/(?:start|parse-cv|[^/]+/(?:retry|turns(?:/stream)?|finish|transcriptions))"));
    }
    @Bean
    public WebMvcConfigurer aiPolicyGate(AiPolicyService policy) {
        return new WebMvcConfigurer() {
            @Override public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new HandlerInterceptor() {
                    @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                        var matched = request.getAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                        String path = matched == null ? request.getRequestURI().substring(request.getContextPath().length()) : matched.toString();
                        // An already-accepted stream may finish; guard its initial request only.
                        if (request.getDispatcherType() != jakarta.servlet.DispatcherType.ASYNC && requiresAi(request.getMethod(), path)) policy.requireCurrentAccess();
                        return true;
                    }
                });
            }
        };
    }
}
