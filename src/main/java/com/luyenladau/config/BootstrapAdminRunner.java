package com.luyenladau.config;

import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.common.enums.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.*;

@Component @Profile({"prod", "production"}) @RequiredArgsConstructor
@ConditionalOnProperty(name = "app.bootstrap-admin.enabled", havingValue = "true")
public class BootstrapAdminRunner implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    @Value("${app.bootstrap-admin.email:}") private String email;
    @Value("${app.bootstrap-admin.password-file:}") private String passwordFile;
    @Override @Transactional
    public void run(ApplicationArguments args) throws Exception {
        if (users.countByRoleAndEnabled(Role.ADMIN, true) > 0) return;
        String address = email.trim().toLowerCase(java.util.Locale.ROOT);
        if (!address.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || passwordFile.isBlank()) throw new IllegalStateException("Configure bootstrap admin email and password file");
        var path = Path.of(passwordFile);
        if (Files.size(path) > 256) throw new IllegalStateException("Bootstrap password file is too large");
        String password = Files.readString(path).strip();
        if (password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 64) throw new IllegalStateException("Bootstrap password must contain 12-64 bytes");
        if (!users.findAllByEmailIgnoreCase(address).isEmpty()) throw new IllegalStateException("Bootstrap will not elevate an existing account; use the admin recovery procedure");
        users.save(User.builder().email(address).username("admin_" + java.util.UUID.randomUUID().toString().substring(0, 8))
                .password(passwords.encode(password)).role(Role.ADMIN).authProvider(AuthProvider.LOCAL).emailVerified(true).build());
    }
}
