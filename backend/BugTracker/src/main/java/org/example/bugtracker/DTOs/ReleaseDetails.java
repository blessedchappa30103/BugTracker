package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.BugFixRelease;

import java.util.List;

public record ReleaseDetails(
        ReleaseResponse release,
        List<BugFixReleaseResponse> links
) {
}
