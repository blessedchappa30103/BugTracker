package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record ReleaseData(
        @NotBlank String version,
        @NotBlank String name,
        @NotBlank @Size(max = 5000) String description,
        Instant plannedDate
) {
}
