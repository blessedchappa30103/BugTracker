package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;

import java.time.Instant;
import java.util.UUID;

public record AdminUserResponse(
        UUID id,
        String fullName,
        String email,
        SystemRole role,
        boolean active,
        boolean locked,
        Instant createdAt,
        Instant lastLoginAt,
        Instant accessCreatedAt
) {
    public static AdminUserResponse mapToResponse(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getSystemRole(),
                user.isActive(),
                user.isLocked(),
                user.getCreatedAt(),
                user.getAccessCreatedAt(),
                user.getLastLoginAt()
        );
    }
}