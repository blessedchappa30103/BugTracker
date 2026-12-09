package org.example.bugtracker.DTOs;

import java.time.Instant;

public record DeadlineRequest(
        Instant deadline
) {
}
