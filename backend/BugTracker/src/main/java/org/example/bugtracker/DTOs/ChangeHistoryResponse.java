package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.ChangeHistory;

import java.time.Instant;
import java.util.UUID;

public record ChangeHistoryResponse(
        UUID id,
        String fieldName,
        String oldValue,
        String newValue,
        Instant changedAt,
        UUID changedById,
        String changedByFullName
) {
    public static ChangeHistoryResponse mapToResponse(
            ChangeHistory changeHistory
    ) {
        return new ChangeHistoryResponse(
                changeHistory.getId(),
                changeHistory.getFieldName(),
                changeHistory.getOldValue(),
                changeHistory.getNewValue(),
                changeHistory.getChangedAt(),
                changeHistory.getChangedBy().getId(),
                changeHistory.getChangedBy().getFullName()
        );
    }
}