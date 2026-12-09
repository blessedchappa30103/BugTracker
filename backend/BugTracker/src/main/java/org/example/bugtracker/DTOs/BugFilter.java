package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.enums.BugPriority;
import org.example.bugtracker.entity.enums.BugStatus;

public record BugFilter(
        BugStatus status,
        BugPriority priority,
        String query,
        boolean assignedToMe
) {
}
