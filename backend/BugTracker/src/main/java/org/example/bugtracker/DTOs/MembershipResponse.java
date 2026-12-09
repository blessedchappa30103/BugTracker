package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.ProjectMembership;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.example.bugtracker.entity.enums.ProjectRole;

import java.time.Instant;
import java.util.UUID;

public record MembershipResponse(
        UUID id,
        UUID userId,
        String userFullName,
        UUID projectId,
        ProjectRole role,
        MembershipStatus status,
        Instant joinedAt,
        Instant leftAt
) {
    public static MembershipResponse mapToResponse(
            ProjectMembership membership
    ) {
        return new MembershipResponse(
                membership.getId(),
                membership.getUser().getId(),
                membership.getUser().getFullName(),
                membership.getProject().getId(),
                membership.getRole(),
                membership.getStatus(),
                membership.getJoinedAt(),
                membership.getLeftAt()
        );
    }
}