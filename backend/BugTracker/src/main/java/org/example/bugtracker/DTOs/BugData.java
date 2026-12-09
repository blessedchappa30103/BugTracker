package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.example.bugtracker.entity.enums.BugPriority;

import java.time.Instant;

public record BugData(
        @NotBlank String title,
        @NotBlank String description,
        @NotNull BugPriority priority,
        String stepsToReproduce,
        String expectedResult,
        String actualResult,
        Instant deadline
        ) {
}
