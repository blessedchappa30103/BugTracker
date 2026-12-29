package org.example.bugtracker.service;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.UserData;
import org.example.bugtracker.DTOs.UserUpdateData;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.PasswordValidator;
import org.example.bugtracker.security.UserContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.access.AccessDeniedException;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessControlService accessControlService;

    public User createUser(
            UserContext user,
            UserData data
    )  {
        accessControlService.lockUserForOperation(user);

        requireGlobalAdmin(user);

        String fullName = FullNameValidator.normalizeAndValidate(data.fullName());
        String email = normalizeEmail(data.email());

        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException(
                    "Email is already registered"
            );
        }

        PasswordValidator.validate(data.initialPassword());

        User newUser = new User();

        newUser.setFullName(fullName);
        newUser.setEmail(email);
        newUser.setCredential(
                passwordEncoder.encode(data.initialPassword())
        );
        newUser.setSystemRole(data.role());
        newUser.setActive(true);
        newUser.setLocked(false);

        return userRepository.save(newUser);
    }

    public User updateUser(
            UserContext user,
            UUID userId,
            UserUpdateData data
    )  {
        requireGlobalAdmin(user);

        accessControlService.lockUsersForAccountUpdate(user, userId);
        requireGlobalAdmin(user);

        User target = findUser(userId);

        String fullName = data.fullName();
        if (fullName == null || !fullName.equals(target.getFullName())) {
            fullName = FullNameValidator.normalizeAndValidate(fullName);
        }
        String email = normalizeEmail(data.email());

        if (userRepository.existsByEmailAndIdNot(email, userId)) {
            throw new IllegalStateException(
                    "Email is already registered"
            );
        }

        target.setFullName(fullName);
        target.setEmail(email);

        return target;
    }

    public User setActive(
            UserContext user,
            UUID userId,
            boolean active
    ) {
        requireGlobalAdmin(user);

        if (!active && user.userId().equals(userId)) {
            throw new IllegalStateException(
                    "Cannot deactivate yourself"
            );
        }

        accessControlService.lockUsersForAccountUpdate(user, userId);
        requireGlobalAdmin(user);

        User target = findUser(userId);

        target.setActive(active);

        return target;
    }

    public void setAccountLocked(
            UserContext user,
            UUID userId,
            boolean locked
    )  {
        requireGlobalAdmin(user);

        if (locked && user.userId().equals(userId)) {
            throw new IllegalStateException(
                    "Cannot lock yourself"
            );
        }

        accessControlService.lockUsersForAccountUpdate(user, userId);
        requireGlobalAdmin(user);

        User target = findUser(userId);

        target.setLocked(locked);
    }

    @Transactional(readOnly = true)
    public Collection<User> getUsers(UserContext user)  {

        requireGlobalAdmin(user);

        return userRepository.findAll();
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new EntityNotFoundException("User not found")
                );
    }

    private void requireGlobalAdmin(UserContext user)  {

        AccessDecision decision =
                accessControlService.checkGlobalAdmin(user);

        if (!decision.allowed()) {
            throw new AccessDeniedException(decision.reason());
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
