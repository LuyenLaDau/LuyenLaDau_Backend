package com.luyenladau.config;

import com.luyenladau.common.enums.Role;
import com.luyenladau.domain.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class SingleAdminBootstrapTest {
    @TempDir Path temporary;

    @Test void bootstrapNeverCreatesAnotherAdministratorEvenWhenTheExistingOneIsDisabled() throws Exception {
        var users = mock(UserRepository.class); var passwords = mock(PasswordEncoder.class);
        when(users.existsByRole(Role.ADMIN)).thenReturn(true);
        new BootstrapAdminRunner(users, passwords).run(new DefaultApplicationArguments());
        verify(users, never()).save(any()); verifyNoInteractions(passwords);
    }

    @Test void bootstrapCanCreateTheFirstAdministrator() throws Exception {
        var users = mock(UserRepository.class); var passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("encoded-password");
        var runner = new BootstrapAdminRunner(users, passwords);
        Path file = temporary.resolve("password"); Files.writeString(file, "BootstrapPassword123!");
        ReflectionTestUtils.setField(runner, "email", "admin@example.test");
        ReflectionTestUtils.setField(runner, "passwordFile", file.toString());
        runner.run(new DefaultApplicationArguments());
        verify(users).save(argThat(user -> user.getRole() == Role.ADMIN && "admin@example.test".equals(user.getEmail())));
    }

    @Test void demoSeederDoesNotCreateASecondAdministratorUnderAnotherEmail() {
        var users = mock(UserRepository.class); var passwords = mock(PasswordEncoder.class);
        when(users.existsByEmail("user@luyenladau.com")).thenReturn(true);
        when(users.existsByRole(Role.ADMIN)).thenReturn(true);
        new UserDataSeeder(users, passwords).run();
        verify(users, never()).save(any()); verifyNoInteractions(passwords);
    }

    @Test void demoSeederCanCreateTheFirstAdministrator() {
        var users = mock(UserRepository.class); var passwords = mock(PasswordEncoder.class);
        when(users.existsByEmail("user@luyenladau.com")).thenReturn(true);
        new UserDataSeeder(users, passwords).run();
        verify(users).save(argThat(user -> user.getRole() == Role.ADMIN));
    }
}
