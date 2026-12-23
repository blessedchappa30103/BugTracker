package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.example.bugtracker.entity.enums.BugPriority;

import java.time.Instant;

public record BugData(
        @NotBlank String title,
        @NotBlank @Size(max = 10000) String description,
        @NotNull BugPriority priority,
        @Size(max = 10000) String stepsToReproduce,
        @Size(max = 5000) String expectedResult,
        @Size(max = 5000) String actualResult,
        Instant deadline
        ) {
}
