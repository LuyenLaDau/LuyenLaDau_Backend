package com.luyenladau.config;

import com.luyenladau.domain.auth.service.CustomUserDetailsService;
import com.luyenladau.domain.auth.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final String ACCESS_COOKIE = "lld_access_token";

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    @Value("${app.cors.allowed-origins}") private String allowedOrigins;

    @Override
    protected boolean shouldNotFilterAsyncDispatch() { return false; }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        final boolean bearer = authHeader != null && authHeader.startsWith("Bearer ");
        String cookieToken = null;
        if (!bearer && request.getCookies() != null) {
            for (var cookie : request.getCookies()) {
                if (ACCESS_COOKIE.equals(cookie.getName())) { cookieToken = cookie.getValue(); break; }
            }
        }
        if (!bearer && cookieToken == null) {
            filterChain.doFilter(request, response);
            return;
        }
        // Browsers send an Origin on unsafe cross-origin requests. Require an exact
        // allowed origin whenever ambient cookie credentials authenticate a write.
        if (!bearer && !request.getMethod().matches("GET|HEAD|OPTIONS")) {
            String origin = request.getHeader("Origin");
            if (origin == null || Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim).noneMatch(origin::equals)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
        }

        final String jwt = bearer ? authHeader.substring(7) : cookieToken;

        try {
            if (jwtService.validateToken(jwt)) {
                final String userEmail = jwtService.extractUsername(jwt);

                if (userEmail != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    UserDetails userDetails = userDetailsService.loadUserByUsername(userEmail);

                    if (jwtService.isTokenValid(jwt, userDetails)) {
                        UsernamePasswordAuthenticationToken authToken =
                                new UsernamePasswordAuthenticationToken(
                                        userDetails,
                                        null,
                                        userDetails.getAuthorities()
                                );
                        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authToken);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Cannot set user authentication: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }
}
