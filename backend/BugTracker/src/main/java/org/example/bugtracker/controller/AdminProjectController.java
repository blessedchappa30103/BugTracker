package org.example.bugtracker.controller;

import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.ProjectResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.ProjectService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/projects")
public class AdminProjectController {

    private final ProjectService projectService;
    private final UserContextProvider userContextProvider;

    @GetMapping
    public List<ProjectResponse> getAllProjects() {
        return projectService.getAllProjects(
                        userContextProvider.getCurrentUser()
                )
                .stream()
                .map(ProjectResponse::mapToResponse)
                .toList();
    }
}