package com.luyenladau.config;

import com.luyenladau.domain.auth.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real servlet requests cover error dispatch that MockMvc does not exercise. */
@SpringBootTest(classes = SecurityAuthorizationHttpTest.Config.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"logging.level.root=WARN", "spring.flyway.enabled=false"})
class SecurityAuthorizationHttpTest {
    @Configuration @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class, Probe.class}) static class Config {}
    @RestController static class Probe {
        @GetMapping("/admin/probe") String admin() { return "admin"; }
        @GetMapping("/identity") String user() { return "user"; }
    }
    @Autowired TestRestTemplate client;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;

    @BeforeEach void prepare() {
        when(jwt.validateToken("fixture")).thenReturn(true);
        when(jwt.extractUsername("fixture")).thenReturn("owner@example.test");
        when(jwt.isTokenValid(eq("fixture"), any())).thenReturn(true);
        when(users.loadUserByUsername("owner@example.test")).thenReturn(User.withUsername("owner@example.test").password("unused").roles("USER").build());
    }
    private ResponseEntity<String> get(String path, String token) {
        var headers = new HttpHeaders(); if (token != null) headers.setBearerAuth(token);
        return client.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }
    @Test void authenticatedNonAdminGetsJson403WithoutBecomingUnauthenticated() {
        var denied = get("/admin/probe", "fixture");
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(denied.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(denied.getBody()).contains("1100");
        assertThat(get("/identity", "fixture").getStatusCode()).isEqualTo(HttpStatus.OK);
    }
    @Test void anonymousAndInvalidTokensStillGet401() {
        assertThat(get("/admin/probe", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/admin/probe", "invalid").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
