package com.luyenladau.config;

import lombok.RequiredArgsConstructor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.exception.ErrorCode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    private static final String[] PUBLIC_ENDPOINTS = {
            "/auth/login", "/auth/register", "/auth/google", "/auth/refresh", "/auth/logout", "/auth/health",
            "/auth/forgot-password", "/auth/reset-password", "/auth/verify-email", "/auth/verification-code",
            "/interviews/personas", "/api/interviews/personas",
            "/actuator/health",
            "/actuator/health/liveness", "/actuator/health/readiness",
            "/"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {
                }) // Enable CORS with CorsConfig bean
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler((request, response, denied) -> {
                            // Write the response directly; sendError dispatches to /error,
                            // where a stateless security context can turn a 403 into a 401.
                            var error = ErrorCode.ACCESS_DENIED;
                            response.setStatus(error.getStatusCode().value());
                            response.setContentType("application/json");
                            objectMapper.writeValue(response.getOutputStream(), ApiResponse.builder()
                                    .code(error.getCode()).message(error.getMessage()).build());
                        }))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/guest").permitAll()
                        .requestMatchers(HttpMethod.GET, "/trials/status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/cv/rate").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/cv/{id}/storage").permitAll()
                        .requestMatchers(HttpMethod.GET, "/trials/cv/{id}", "/trials/cv/{id}/document").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/interviews/start").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/interviews/parse-cv").permitAll()
                        .requestMatchers(HttpMethod.GET, "/trials/interviews/{sessionId}").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/interviews/{sessionId}/turns").permitAll()
                        .requestMatchers(HttpMethod.POST, "/trials/interviews/{sessionId}/finish").permitAll()
                        .requestMatchers(HttpMethod.GET, "/trials/interviews/{sessionId}/feedback").permitAll()
                        // Service-to-service media checks authenticate the internal key in their controller.
                        .requestMatchers(HttpMethod.GET, "/internal/ai-access/{owner}").permitAll()
                        // Reading the question bank is public; every mutation requires ADMIN.
                        .requestMatchers(HttpMethod.GET, "/question-bank/**", "/api/question-bank/**").permitAll()
                        .requestMatchers("/question-bank/**", "/api/question-bank/**").hasRole("ADMIN")
                        // Problem browsing is public; run/submit/history require auth
                        .requestMatchers(HttpMethod.GET, "/api/problems", "/api/problems/{id}").permitAll()
                        // Admin endpoints require ADMIN role
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
