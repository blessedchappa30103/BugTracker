package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.*;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.ReleaseService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReleaseController {

    private final ReleaseService releaseService;
    private final UserContextProvider userContextProvider;

    @PostMapping("/projects/{projectId}/releases")
    @ResponseStatus(HttpStatus.CREATED)
    public ReleaseResponse planRelease(
            @PathVariable UUID projectId,
            @Valid @RequestBody ReleaseData data
    ) {
        return ReleaseResponse.mapToResponse(
                releaseService.planRelease(
                        userContextProvider.getCurrentUser(),
                        projectId,
                        data
                )
        );
    }

    @PutMapping("/releases/{releaseId}")
    public ReleaseResponse updateRelease(
            @PathVariable UUID releaseId,
            @Valid @RequestBody ReleaseData data
    ) {
        return ReleaseResponse.mapToResponse(
                releaseService.updateRelease(
                        userContextProvider.getCurrentUser(),
                        releaseId,
                        data
                )
        );
    }

    @PutMapping("/bugs/{bugId}/planned-release/{releaseId}")
    public BugResponse assignPlannedRelease(
            @PathVariable UUID bugId,
            @PathVariable UUID releaseId
    ) {
        return releaseService.assignPlannedRelease(
                userContextProvider.getCurrentUser(),
                bugId,
                releaseId
        );
    }

    @PostMapping("/releases/{releaseId}/bugs/{bugId}")
    @ResponseStatus(HttpStatus.CREATED)
    public BugFixReleaseResponse addBugToRelease(
            @PathVariable UUID releaseId,
            @PathVariable UUID bugId
    ) {
        return BugFixReleaseResponse.mapToResponse(
                releaseService.addBugToRelease(
                        userContextProvider.getCurrentUser(),
                        releaseId,
                        bugId
                )
        );
    }

    @PostMapping("/releases/{releaseId}/publish")
    public ReleaseResponse publishRelease(
            @PathVariable UUID releaseId
    ) {
        return ReleaseResponse.mapToResponse(
                releaseService.publishRelease(
                        userContextProvider.getCurrentUser(),
                        releaseId
                )
        );
    }

    @PostMapping("/releases/{releaseId}/cancel")
    public ReleaseResponse cancelRelease(
            @PathVariable UUID releaseId
    ) {
        return ReleaseResponse.mapToResponse(
                releaseService.cancelRelease(
                        userContextProvider.getCurrentUser(),
                        releaseId
                )
        );
    }

    @PostMapping("/releases/{releaseId}/bugs/{bugId}/cancel")
    public BugFixReleaseResponse cancelFixRelease(
            @PathVariable UUID releaseId,
            @PathVariable UUID bugId
    )  {
        return BugFixReleaseResponse.mapToResponse(
                releaseService.cancelFixRelease(
                        userContextProvider.getCurrentUser(),
                        releaseId,
                        bugId
                )
        );
    }

    @GetMapping("/releases/{releaseId}")
    public ReleaseDetails getRelease(
            @PathVariable UUID releaseId
    )  {
        return releaseService.getRelease(
                userContextProvider.getCurrentUser(),
                releaseId
        );
    }

    @GetMapping("/releases/{releaseId}/history")
    public List<ChangeHistoryResponse> getReleaseHistory(
            @PathVariable UUID releaseId
    ) {
        return releaseService.getReleaseHistory(
                userContextProvider.getCurrentUser(),
                releaseId
        );
    }

    @GetMapping("/projects/{projectId}/releases")
    public List<ReleaseResponse> getReleases(
            @PathVariable UUID projectId
    ) {
        return releaseService.getReleases(
                        userContextProvider.getCurrentUser(),
                        projectId
                )
                .stream()
                .map(ReleaseResponse::mapToResponse)
                .toList();
    }
}