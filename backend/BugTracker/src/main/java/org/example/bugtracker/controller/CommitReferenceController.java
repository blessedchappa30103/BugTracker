package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.CommitReferenceResponse;
import org.example.bugtracker.DTOs.ReferenceData;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.CommitReferenceService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CommitReferenceController {

    private final CommitReferenceService commitReferenceService;
    private final UserContextProvider userContextProvider;

    @PostMapping("/bugs/{bugId}/references")
    @ResponseStatus(HttpStatus.CREATED)
    public CommitReferenceResponse addReference(
            @PathVariable UUID bugId,
            @Valid @RequestBody ReferenceData data
    )  {
        return CommitReferenceResponse.mapToResponse(
                commitReferenceService.addReference(
                        userContextProvider.getCurrentUser(),
                        bugId,
                        data
                )
        );
    }

    @GetMapping("/bugs/{bugId}/references")
    public List<CommitReferenceResponse> getReferences(
            @PathVariable UUID bugId
    ) {
        return commitReferenceService.getReferences(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @PutMapping("/references/{refId}")
    public CommitReferenceResponse updateReference(
            @PathVariable UUID refId,
            @Valid @RequestBody ReferenceData data
    )  {
        return commitReferenceService.updateReference(
                userContextProvider.getCurrentUser(),
                refId,
                data
        );
    }
}