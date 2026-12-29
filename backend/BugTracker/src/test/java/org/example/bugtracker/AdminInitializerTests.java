package org.example.bugtracker;

import org.example.bugtracker.bootstrap.AdminInitializer;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminInitializerTests {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final DefaultApplicationArguments arguments = new DefaultApplicationArguments();

    @Test
    void createsFirstAdministratorWithNormalizedName() {
        when(passwords.encode("Local test password")).thenReturn("Encoded password");
        initializer("  Админ-Мария D’Angelo  ").run(arguments);

        ArgumentCaptor<User> result = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(result.capture());
        assertThat(result.getValue().getFullName()).isEqualTo("Админ-Мария D’Angelo");
        assertThat(result.getValue().getSystemRole()).isEqualTo(SystemRole.GLOBAL_ADMIN);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Я", "Admin123", "Admin\n", "😀 Admin"})
    void rejectsInvalidNameBeforeSavingFirstAdministrator(String name) {
        assertThatThrownBy(() -> initializer(name).run(arguments))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Full name");
        verify(users, never()).saveAndFlush(any(User.class));
    }

    @Test
    void leavesAnExistingAdministratorAlone() {
        when(users.existsBySystemRole(SystemRole.GLOBAL_ADMIN)).thenReturn(true);
        initializer("Legacy name123").run(arguments);
        verify(users, never()).saveAndFlush(any(User.class));
    }

    private AdminInitializer initializer(String fullName) {
        AdminInitializer initializer = new AdminInitializer(users, passwords);
        ReflectionTestUtils.setField(initializer, "fullName", fullName);
        ReflectionTestUtils.setField(initializer, "email", "admin@example.test");
        ReflectionTestUtils.setField(initializer, "password", "Local test password");
        return initializer;
    }
}
