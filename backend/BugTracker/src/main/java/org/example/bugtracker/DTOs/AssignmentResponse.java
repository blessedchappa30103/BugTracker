package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Assignment;
import org.example.bugtracker.entity.enums.AssignmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AssignmentResponse(
        UUID id,
        UUID bugId,
        UUID executorId,
        String executorFullName,
        UUID assignedById,
        String assignedByFullName,
        Instant assignedAt,
        Instant endedAt,
        AssignmentStatus status
) {
    public static AssignmentResponse mapToResponse(
            Assignment assignment
    ) {
        return new AssignmentResponse(
                assignment.getId(),
                assignment.getBug().getId(),
                assignment.getExecutor().getId(),
                assignment.getExecutor().getFullName(),
                assignment.getAssignedBy().getId(),
                assignment.getAssignedBy().getFullName(),
                assignment.getAssignedAt(),
                assignment.getEndedAt(),
                assignment.getStatus()
        );
    }
}