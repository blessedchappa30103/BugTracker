package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.example.bugtracker.entity.enums.CommitReferenceType;

public record ReferenceData(
        @NotNull
        CommitReferenceType type,

        @NotBlank
        String url,

        String description
) {
}
