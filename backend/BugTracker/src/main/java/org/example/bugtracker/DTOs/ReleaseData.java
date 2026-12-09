package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record ReleaseData(
        @NotBlank String version,
        @NotBlank String name,
        @NotBlank String description,
        Instant plannedDate
) {
}
