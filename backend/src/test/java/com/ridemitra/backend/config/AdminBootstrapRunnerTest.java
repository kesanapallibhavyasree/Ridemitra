package com.ridemitra.backend.config;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void bootstrapRunnerIsDisabledByDefaultViaConditionalAnnotation() {
        ConditionalOnProperty annotation = AdminBootstrapRunner.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(annotation);
        assertEquals("true", annotation.havingValue());
        assertFalse(annotation.matchIfMissing());
        assertEquals("app.security.admin.bootstrap.enabled", annotation.name()[0]);
    }

    @Test
    void createsActiveAdminFromEnvironmentPropertiesWhenNoAdminExists() {
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);
        when(userRepository.existsByEmail("root.admin@ridemitra.com")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("+919800000001")).thenReturn(false);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepository,
                passwordEncoder,
                "RideMitra Admin",
                "Root.Admin@RideMitra.com",
                "+919800000001",
                "StrongAdminPass@2026"
        );

        runner.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());

        User saved = captor.getValue();
        assertEquals("root.admin@ridemitra.com", saved.getEmail());
        assertEquals(UserRole.ADMIN, saved.getRole());
        assertEquals(UserStatus.ACTIVE, saved.getStatus());
        assertNotEquals("StrongAdminPass@2026", saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("StrongAdminPass@2026", saved.getPasswordHash()));
    }

    @Test
    void skipsCreationWhenAdminAlreadyExists() {
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(1L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepository,
                passwordEncoder,
                "RideMitra Admin",
                "",
                "",
                ""
        );

        runner.run();

        verify(userRepository, never()).save(any());
    }

    @Test
    void failsCleanlyWhenEnabledWithoutRequiredCredentials() {
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepository,
                passwordEncoder,
                "RideMitra Admin",
                "",
                "+919800000001",
                ""
        );

        assertThrows(IllegalStateException.class, runner::run);
        verify(userRepository, never()).save(any());
    }
}
