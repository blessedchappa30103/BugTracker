package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotNull;

public record UserLockRequest(
        @NotNull Boolean locked
) {
}
