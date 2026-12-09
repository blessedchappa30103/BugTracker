package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Bug;
import org.example.bugtracker.entity.enums.BugPriority;
import org.example.bugtracker.entity.enums.BugStatus;

import java.time.Instant;
import java.util.UUID;

public record BugResponse(
        UUID id,
        UUID projectId,
        UUID authorId,
        String authorFullName,
        String title,
        String description,
        String stepsToReproduce,
        String expectedResult,
        String actualResult,
        BugPriority priority,
        BugStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant deadline,
        UUID plannedReleaseId
) {
    public static BugResponse mapToResponse(Bug bug) {
        return new BugResponse(
                bug.getId(),
                bug.getProject().getId(),
                bug.getAuthor().getId(),
                bug.getAuthor().getFullName(),
                bug.getTitle(),
                bug.getDescription(),
                bug.getStepsToReproduce(),
                bug.getExpectedResult(),
                bug.getActualResult(),
                bug.getPriority(),
                bug.getStatus(),
                bug.getCreatedAt(),
                bug.getUpdatedAt(),
                bug.getDeadline(),
                bug.getPlannedRelease() == null
                        ? null
                        : bug.getPlannedRelease().getId()
        );
    }
}