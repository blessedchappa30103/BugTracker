package org.example.bugtracker.DTOs;

import jakarta.validation.constraints.NotNull;
import org.example.bugtracker.entity.enums.VerificationResult;

public record VerificationData(

        @NotNull
        VerificationResult result,

        String comment
) {
}