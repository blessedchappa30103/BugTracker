package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserRequest(
        String fullName,

        @NotBlank
        @Email
        @Size(max=150)
        String email,

        @NotBlank
        @Size(min = 8, max = 72)
        String password
) {
}
