package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Release;
import org.example.bugtracker.entity.enums.ReleaseStatus;

import java.awt.*;
import java.time.Instant;
import java.util.UUID;

public record ReleaseResponse(
        UUID id,
        UUID projectId,
        String name,
        String version,
        String description,
        ReleaseStatus status,
        Instant plannedDate,
        Instant releasedAt
) {
    public static ReleaseResponse mapToResponse(Release release){
        return new ReleaseResponse(
                release.getId(),
                release.getProject().getId(),
                release.getName(),
                release.getVersion(),
                release.getDescription(),
                release.getStatus(),
                release.getPlannedDate(),
                release.getReleasedAt()
        );
    }
}
