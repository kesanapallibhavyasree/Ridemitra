package com.ridemitra.backend.config;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Controlled, disabled-by-default bootstrap runner for creating the initial ADMIN account
 * strictly from environment variables when explicitly enabled.
 * Never hardcodes administrator credentials.
 */
@Component
@ConditionalOnProperty(name = "app.security.admin.bootstrap.enabled", havingValue = "true", matchIfMissing = false)
public class AdminBootstrapRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String fullName;
    private final String email;
    private final String phoneNumber;
    private final String rawPassword;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.security.admin.bootstrap.full-name:RideMitra System Admin}") String fullName,
            @Value("${app.security.admin.bootstrap.email:}") String email,
            @Value("${app.security.admin.bootstrap.phone-number:}") String phoneNumber,
            @Value("${app.security.admin.bootstrap.password:}") String rawPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.rawPassword = rawPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.countByRole(UserRole.ADMIN) > 0) {
            log.info("Admin bootstrap skipped: at least one ADMIN user already exists.");
            return;
        }

        if (email == null || email.isBlank() || phoneNumber == null || phoneNumber.isBlank()
                || rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalStateException(
                    "Admin bootstrap is enabled, but required environment properties "
                            + "(ADMIN_BOOTSTRAP_EMAIL, ADMIN_BOOTSTRAP_PHONE, ADMIN_BOOTSTRAP_PASSWORD) are missing."
            );
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String trimmedPhone = phoneNumber.trim();
        String trimmedName = (fullName == null || fullName.isBlank()) ? "RideMitra System Admin" : fullName.trim();

        if (rawPassword.length() < 8) {
            throw new IllegalStateException("Bootstrap admin password must be at least 8 characters long.");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalStateException("Cannot bootstrap admin: configured email is already in use.");
        }
        if (userRepository.existsByPhoneNumber(trimmedPhone)) {
            throw new IllegalStateException("Cannot bootstrap admin: configured phone number is already in use.");
        }

        User adminUser = new User(
                trimmedName,
                normalizedEmail,
                trimmedPhone,
                passwordEncoder.encode(rawPassword),
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        userRepository.save(adminUser);
        log.info("Initial ACTIVE ADMIN account created cleanly via environment configuration for email={}.", normalizedEmail);
    }
}
