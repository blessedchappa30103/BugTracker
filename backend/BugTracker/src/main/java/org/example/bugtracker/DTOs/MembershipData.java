package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.example.bugtracker.entity.enums.ProjectRole;

import java.util.UUID;

public record MembershipData(
        @NotNull UUID userId,
        @NotNull ProjectRole role,
        @NotNull MembershipStatus status
        ) {
}
