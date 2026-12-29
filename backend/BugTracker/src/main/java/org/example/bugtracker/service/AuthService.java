package org.example.bugtracker.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.LoginRequest;
import org.example.bugtracker.DTOs.UserRequest;
import org.example.bugtracker.DTOs.UserResponse;
import org.example.bugtracker.DTOs.ValidationResult;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.CustomUserDetails;
import org.example.bugtracker.security.PasswordValidator;
import org.example.bugtracker.security.UserContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final ValidationService validationService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final AccessControlService accessControlService;

    @Transactional
    public UserResponse register(UserRequest request) {

        String fullName = FullNameValidator.normalizeAndValidate(request.fullName());
        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException(
                    "Email is already registered"
            );
        }

        PasswordValidator.validate(request.password());

        User user = new User();

        user.setFullName(fullName);
        user.setEmail(email);
        user.setCredential(
                passwordEncoder.encode(request.password())
        );
        user.setSystemRole(SystemRole.USER);
        user.setActive(true);
        user.setLocked(false);

        return UserResponse.mapToResponse(
                userRepository.save(user)
        );
    }

    @Transactional
    public void login(
            LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        ValidationResult result = validationService.validateLogin(
                request.email(),
                request.password()
        );

        if (!result.valid()) {
            throw new IllegalArgumentException(result.reason());
        }
        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                normalizeEmail(request.email()),
                                request.password()
                        )
                );

        CustomUserDetails principal =
                (CustomUserDetails) authentication.getPrincipal();

        User user = accessControlService.lockUserForUpdate(principal.getUserId())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found")
                );

        requireAvailableUser(user);

        // The password may have changed while login waited for the user lock.
        if (!passwordEncoder.matches(request.password(), user.getCredential())) {
            throw new BadCredentialsException("Bad credentials");
        }

        user.setLastLoginAt(Instant.now());

        if (httpRequest.getSession(false) != null) {
            httpRequest.changeSessionId();
        }

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(
                context,
                httpRequest,
                httpResponse
        );
    }

    @Transactional(readOnly = true)
    public UserResponse me(UserContext user) {

        return UserResponse.mapToResponse(
                findAvailableUser(user)
        );
    }

    public void logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        SecurityContextLogoutHandler logoutHandler =
                new SecurityContextLogoutHandler();

        logoutHandler.setSecurityContextRepository(
                securityContextRepository
        );

        logoutHandler.logout(
                request,
                response,
                authentication
        );
    }

    @Transactional
    public void changePassword(
            UserContext user,
            String oldPassword,
            String newPassword
    ) {
        User currentUser = accessControlService.lockUserForUpdate(user.userId())
                .orElseThrow(() -> new AccessDeniedException("User not found"));
        requireAvailableUser(currentUser);

        if (!passwordEncoder.matches(
                oldPassword,
                currentUser.getCredential()
        )) {
            throw new IllegalArgumentException(
                    "Incorrect current password"
            );
        }

        PasswordValidator.validate(newPassword);

        if (passwordEncoder.matches(
                newPassword,
                currentUser.getCredential()
        )) {
            throw new IllegalArgumentException(
                    "New password must differ from current password"
            );
        }

        currentUser.setCredential(
                passwordEncoder.encode(newPassword)
        );
    }

    private User findAvailableUser(UserContext user) {

        User currentUser = userRepository.findById(user.userId())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found")
                );

        requireAvailableUser(currentUser);
        return currentUser;
    }

    private void requireAvailableUser(User user) {
        if (!user.isActive() || user.isLocked()) {
            throw new AccessDeniedException("User is unavailable");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
