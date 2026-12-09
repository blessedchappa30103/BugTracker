package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.BugFixRelease;
import org.example.bugtracker.entity.enums.FixReleaseStatus;

import java.time.Instant;
import java.util.UUID;

public record BugFixReleaseResponse(
        UUID id,
        UUID bugId,
        UUID releaseId,
        Instant createdAt,
        String releasesNotes,
        FixReleaseStatus status
) {
    public static BugFixReleaseResponse mapToResponse(BugFixRelease bugFixRelease){
        return new BugFixReleaseResponse(
                bugFixRelease.getId(),
                bugFixRelease.getBug().getId(),
                bugFixRelease.getRelease().getId(),
                bugFixRelease.getCreatedAt(),
                bugFixRelease.getReleaseNotes(),
                bugFixRelease.getStatus()
        );
    }
}
