package org.example.bugtracker.security;

import org.example.bugtracker.entity.User;

import java.util.UUID;

public class CustomUserDetails
        extends org.springframework.security.core.userdetails.User {

    private static final long serialVersionUID = 1L;

    private final UUID userId;

    public CustomUserDetails(User user) {
        super(
                user.getEmail(),
                user.getCredential(),
                user.isActive(),
                true,
                true,
                !user.isLocked(),
                java.util.List.of(
                        new org.springframework.security.core.authority
                                .SimpleGrantedAuthority(
                                "ROLE_" + user.getSystemRole().name()
                        )
                )
        );

        this.userId = user.getId();
    }

    public UUID getUserId() {
        return userId;
    }
}