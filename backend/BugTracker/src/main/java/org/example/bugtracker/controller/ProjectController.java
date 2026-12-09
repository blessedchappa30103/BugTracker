package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.MembershipData;
import org.example.bugtracker.DTOs.MembershipResponse;
import org.example.bugtracker.DTOs.ProjectData;
import org.example.bugtracker.DTOs.ProjectResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.ProjectService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final UserContextProvider userContextProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(
            @Valid @RequestBody ProjectData data
    ) {
        return ProjectResponse.mapToResponse(
                projectService.createProject(
                        userContextProvider.getCurrentUser(),
                        data
                )
        );
    }

    @GetMapping("/{projectId}")
    public ProjectResponse getProject(
            @PathVariable UUID projectId
    )  {
        return ProjectResponse.mapToResponse(
                projectService.getProject(
                        userContextProvider.getCurrentUser(),
                        projectId
                )
        );
    }

    @GetMapping("/{projectId}/members")
    public List<MembershipResponse> listMembers(
            @PathVariable UUID projectId
    )  {
        return projectService.listMembers(
                userContextProvider.getCurrentUser(),
                projectId
        );
    }

    @PutMapping("/{projectId}")
    public ProjectResponse updateProject(
            @PathVariable UUID projectId,
            @Valid @RequestBody ProjectData data
    )  {
        return ProjectResponse.mapToResponse(
                projectService.updateProject(
                        userContextProvider.getCurrentUser(),
                        projectId,
                        data
                )
        );
    }

    @PostMapping("/{projectId}/archive")
    public ProjectResponse archiveProject(
            @PathVariable UUID projectId
    ){
        return ProjectResponse.mapToResponse(
                projectService.archiveProject(
                        userContextProvider.getCurrentUser(),
                        projectId
                )
        );
    }

    @PutMapping("/{projectId}/members")
    public MembershipResponse manageMembership(
            @PathVariable UUID projectId,
            @Valid @RequestBody MembershipData data
    ) {
        return MembershipResponse.mapToResponse(
                projectService.manageMembership(
                        userContextProvider.getCurrentUser(),
                        projectId,
                        data
                )
        );
    }

    @PutMapping("/{projectId}/manager/{userId}")
    public MembershipResponse appointManager(
            @PathVariable UUID projectId,
            @PathVariable UUID userId
    ) {
        return MembershipResponse.mapToResponse(
                projectService.appointManager(
                        userContextProvider.getCurrentUser(),
                        projectId,
                        userId
                )
        );
    }
    @GetMapping
    public List<ProjectResponse> getProjects() {
        return projectService.getProjects(
                        userContextProvider.getCurrentUser()
                )
                .stream()
                .map(ProjectResponse::mapToResponse)
                .toList();
    }

    @GetMapping("/{projectId}/membership")
    public MembershipResponse getCurrentMembership(
            @PathVariable UUID projectId
    ) {
        return projectService.getCurrentMembership(
                userContextProvider.getCurrentUser(),
                projectId
        );
    }
}
