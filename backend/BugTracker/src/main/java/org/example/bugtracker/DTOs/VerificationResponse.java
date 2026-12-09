package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Verification;
import org.example.bugtracker.entity.enums.VerificationResult;

import java.time.Instant;
import java.util.UUID;

public record VerificationResponse(
        UUID id,
        UUID bugId,
        UUID testerId,
        String testerFullName,
        VerificationResult result,
        String comment,
        Instant verifiedAt
) {
    public static VerificationResponse mapToResponse(
            Verification verification
    ) {
        return new VerificationResponse(
                verification.getId(),
                verification.getBug().getId(),
                verification.getTester().getId(),
                verification.getTester().getFullName(),
                verification.getResult(),
                verification.getComment(),
                verification.getVerifiedAt()
        );
    }
}