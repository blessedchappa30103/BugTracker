package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.example.bugtracker.entity.enums.VerificationResult;

public record VerificationData(

        @NotNull
        VerificationResult result,

        @Size(max = 5000) String comment
) {
}
