package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.entity.User;

import java.util.UUID;

public record UserResponse(
        UUID id,
        String fullName,
        String email,
        SystemRole role
) {
    public static UserResponse mapToResponse(User user){
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getSystemRole()
        );
    }
}
