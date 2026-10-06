package com.luyenladau.config;

import com.luyenladau.common.enums.AuthProvider;
import com.luyenladau.common.enums.Role;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the database with default user and admin accounts on first startup.
 * Skips accounts that already exist (by email).
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(1) // Run before other seeders
public class UserDataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        int created = 0;

        // --- Seed USER account ---
        if (!userRepository.existsByEmail("user@luyenladau.com")) {
            User user = User.builder()
                    .username("user")
                    .email("user@luyenladau.com")
                    .password(passwordEncoder.encode("user123"))
                    .role(Role.USER)
                    .authProvider(AuthProvider.LOCAL)
                    .build();
            userRepository.save(user);
            created++;
            log.info("Seeded USER account: user@luyenladau.com");
        }

        // --- Seed ADMIN account ---
        if (!userRepository.existsByEmail("admin@luyenladau.com")) {
            User admin = User.builder()
                    .username("admin")
                    .email("admin@luyenladau.com")
                    .password(passwordEncoder.encode("admin123"))
                    .role(Role.ADMIN)
                    .authProvider(AuthProvider.LOCAL)
                    .build();
            userRepository.save(admin);
            created++;
            log.info("Seeded ADMIN account: admin@luyenladau.com");
        }

        if (created > 0) {
            log.info(" Seeded {} default account(s).", created);
        } else {
            log.info("Default accounts already exist — skipping user seeding.");
        }
    }
}
