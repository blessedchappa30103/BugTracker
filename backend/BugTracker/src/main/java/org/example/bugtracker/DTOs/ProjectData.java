package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectData(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String description,
        @Size(max = 255) String repositoryUrl
) {
}
