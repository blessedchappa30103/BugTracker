package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignmentRequest(
        @NotNull UUID executorId
        ) {
}
