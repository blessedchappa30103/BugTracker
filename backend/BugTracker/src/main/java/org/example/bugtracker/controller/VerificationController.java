package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.BugResponse;
import org.example.bugtracker.DTOs.VerificationData;
import org.example.bugtracker.DTOs.VerificationResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.VerificationService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/bugs/{bugId}/verifications")
public class VerificationController {

    private final VerificationService verificationService;
    private final UserContextProvider userContextProvider;

    @PostMapping
    public BugResponse verifyFix(
            @PathVariable UUID bugId,
            @Valid @RequestBody VerificationData data
    )  {
        return verificationService.verifyFix(
                userContextProvider.getCurrentUser(),
                bugId,
                data
        );
    }
    @GetMapping
    public List<VerificationResponse> getVerifications(
            @PathVariable UUID bugId
    ) {
        return verificationService.getVerifications(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }
}
