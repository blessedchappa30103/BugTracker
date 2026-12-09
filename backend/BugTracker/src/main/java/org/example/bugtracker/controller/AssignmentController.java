package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.AssignmentRequest;
import org.example.bugtracker.DTOs.AssignmentResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.AssignmentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/bugs/{bugId}/assignments")
public class AssignmentController {

    private final AssignmentService assignmentService;
    private final UserContextProvider userContextProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse assignExecutor(
            @PathVariable UUID bugId,
            @Valid @RequestBody AssignmentRequest request
    )  {
        return AssignmentResponse.mapToResponse(
                assignmentService.assignExecutor(
                        userContextProvider.getCurrentUser(),
                        bugId,
                        request.executorId()
                )
        );
    }

    @PostMapping("/cancel")
    public AssignmentResponse cancelAssignment(
            @PathVariable UUID bugId
    )  {
        return assignmentService.cancelAssignment(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }
    @GetMapping("/current")
    public ResponseEntity<AssignmentResponse> getCurrentAssignment(
            @PathVariable UUID bugId
    ) {
        return assignmentService.getCurrentAssignment(
                        userContextProvider.getCurrentUser(),
                        bugId
                )
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.noContent().build()
                );
    }
}