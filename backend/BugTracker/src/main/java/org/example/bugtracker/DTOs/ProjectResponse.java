package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.enums.ProjectStatus;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String name,
        String description,
        String repositoryUrl,
        Instant createdAt,
        ProjectStatus status,
        Instant archivedAt
) {
    public static ProjectResponse mapToResponse(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getRepositoryUrl(),
                project.getCreatedAt(),
                project.getStatus(),
                project.getArchivedAt()
        );
    }
}
