package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.CommitReference;
import org.example.bugtracker.entity.enums.CommitReferenceType;

import java.time.Instant;
import java.util.UUID;

public record CommitReferenceResponse(
        UUID id,
        UUID bugId,
        UUID creatorId,
        String creatorFullName,
        CommitReferenceType type,
        String url,
        String description,
        Instant addedAt
) {
    public static CommitReferenceResponse mapToResponse(
            CommitReference reference
    ) {
        return new CommitReferenceResponse(
                reference.getId(),
                reference.getBug().getId(),
                reference.getCreator().getId(),
                reference.getCreator().getFullName(),
                reference.getType(),
                reference.getUrl(),
                reference.getDescription(),
                reference.getAddedAt()
        );
    }
}