package org.example.bugtracker.bootstrap;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.PasswordValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "app.bootstrap.admin.enabled",
        havingValue = "true"
)
public class AdminInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap.admin.full-name}")
    private String fullName;

    @Value("${app.bootstrap.admin.email}")
    private String email;

    @Value("${app.bootstrap.admin.password}")
    private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        if (userRepository.existsBySystemRole(
                SystemRole.GLOBAL_ADMIN
        )) {
            log.info("Global administrator already exists");
            return;
        }

        String normalizedEmail = email.trim()
                .toLowerCase(Locale.ROOT);

        if (normalizedEmail.isBlank()
                || normalizedEmail.length() > 150
                || !normalizedEmail.matches(
                "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"
        )) {
            throw new IllegalStateException(
                    "Invalid bootstrap administrator email"
            );
        }

        if (fullName.isBlank() || fullName.trim().length() > 150) {
            throw new IllegalStateException(
                    "Invalid bootstrap administrator name"
            );
        }

        PasswordValidator.validate(password);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalStateException(
                    "Bootstrap administrator email is already registered"
            );
        }

        User admin = new User();

        admin.setFullName(fullName.trim());
        admin.setEmail(normalizedEmail);
        admin.setCredential(passwordEncoder.encode(password));
        admin.setSystemRole(SystemRole.GLOBAL_ADMIN);
        admin.setActive(true);
        admin.setLocked(false);

        userRepository.saveAndFlush(admin);

        log.info("Global administrator successfully created");
    }
}