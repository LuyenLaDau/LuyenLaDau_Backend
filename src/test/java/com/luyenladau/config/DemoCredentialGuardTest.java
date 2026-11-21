package com.luyenladau.config;

import com.luyenladau.domain.auth.entity.User;
import com.luyenladau.domain.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

class DemoCredentialGuardTest {
    @Test void existingPublicDemoPasswordIsRejectedWhenGuardRuns() {
        var users = mock(UserRepository.class);
        var passwords = new BCryptPasswordEncoder();
        when(users.findByEmail("admin@luyenladau.com")).thenReturn(Optional.of(User.builder().password(passwords.encode("admin123")).build()));
        assertThrows(IllegalStateException.class, () -> new DemoCredentialGuard(users, passwords).run(null));
        verify(users, never()).delete(any(User.class));
    }
    @Test void changedCredentialsAreAcceptedWithoutModifyingAccounts() {
        var users = mock(UserRepository.class);
        var passwords = new BCryptPasswordEncoder();
        when(users.findByEmail("admin@luyenladau.com")).thenReturn(Optional.of(User.builder().password(passwords.encode("changed-test-password")).build()));
        assertDoesNotThrow(() -> new DemoCredentialGuard(users, passwords).run(null));
        verify(users, never()).save(any());
    }

    private ApplicationContextRunner contextRunner() {
        return new ApplicationContextRunner()
                .withUserConfiguration(DemoCredentialGuard.class)
                .withBean(UserRepository.class, () -> mock(UserRepository.class))
                .withBean(PasswordEncoder.class, BCryptPasswordEncoder::new);
    }

    @Test void defaultAndDevelopmentStartupDoNotEnableProductionGuard() {
        contextRunner().run(context -> {
            assertThat(context).doesNotHaveBean(DemoCredentialGuard.class);
            verifyNoInteractions(context.getBean(UserRepository.class));
        });
        contextRunner().withPropertyValues("spring.profiles.active=local,dev,demo,test").run(context -> {
            assertThat(context).doesNotHaveBean(DemoCredentialGuard.class);
            verifyNoInteractions(context.getBean(UserRepository.class));
        });
    }

    @Test void bothProductionProfilesEnableTheGuard() {
        for (String profile : new String[]{"prod", "production"}) {
            contextRunner().withPropertyValues("spring.profiles.active=" + profile).run(context -> {
                assertThat(context).hasSingleBean(DemoCredentialGuard.class);
                var users = context.getBean(UserRepository.class);
                var passwords = context.getBean(PasswordEncoder.class);
                when(users.findByEmail("admin@luyenladau.com")).thenReturn(Optional.of(
                        User.builder().password(passwords.encode("admin123")).build()));
                assertThrows(IllegalStateException.class, () -> context.getBean(DemoCredentialGuard.class).run(null));
            });
        }
    }
}
