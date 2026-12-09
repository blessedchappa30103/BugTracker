package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotNull;

public record UserActiveRequest(
        @NotNull Boolean active
) {
}
