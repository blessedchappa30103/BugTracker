package org.example.bugtracker.security;

import lombok.RequiredArgsConstructor;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.repository.UserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import org.springframework.security.access.AccessDeniedException;

@Component
@RequiredArgsConstructor
public class UserContextProvider {

    private final UserRepository userRepository;

    public UserContext getCurrentUser()   {

        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal()
                instanceof CustomUserDetails principal)) {

            throw new AccessDeniedException(
                    "Authentication required"
            );
        }

        User user = userRepository
                .findById(principal.getUserId())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found")
                );

        if (!user.isActive() || user.isLocked()) {
            throw new AccessDeniedException("User is unavailable");
        }

        return new UserContext(user.getId());
    }
}