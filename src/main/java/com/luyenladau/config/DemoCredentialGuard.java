package com.luyenladau.config;

import com.luyenladau.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile({"prod", "production"})
@RequiredArgsConstructor
public class DemoCredentialGuard implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    @Override public void run(ApplicationArguments args) {
        verify("admin@luyenladau.com", "admin123");
        verify("user@luyenladau.com", "user123");
    }
    private void verify(String email, String demoPassword) {
        users.findByEmail(email).filter(user -> user.getPassword() != null && passwords.matches(demoPassword, user.getPassword()))
                .ifPresent(user -> { throw new IllegalStateException("Change the existing demo account password before running with the prod/production profile: " + email); });
    }
}
