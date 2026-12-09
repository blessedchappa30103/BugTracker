package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.*;
import org.example.bugtracker.entity.enums.BugPriority;
import org.example.bugtracker.entity.enums.BugStatus;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.BugContentService;
import org.example.bugtracker.service.BugService;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class BugController {

    private final BugContentService bugContentService;
    private final BugService bugService;
    private final UserContextProvider userContextProvider;

    @PostMapping("/projects/{projectId}/bugs")
    @ResponseStatus(HttpStatus.CREATED)
    public BugResponse createBug(
            @PathVariable UUID projectId,
            @Valid @RequestBody BugData data
    )  {
        return BugResponse.mapToResponse(
                bugService.createBug(
                        userContextProvider.getCurrentUser(),
                        projectId,
                        data
                )
        );
    }

    @GetMapping("/projects/{projectId}/bugs")
    public List<BugResponse> getBugs(
            @PathVariable UUID projectId,

            @RequestParam(required = false)
            BugStatus status,

            @RequestParam(required = false)
            BugPriority priority,

            @RequestParam(required = false)
            String query,

            @RequestParam(defaultValue = "false")
            boolean assignedToMe
    ) {
        BugFilter filter = new BugFilter(
                status,
                priority,
                query,
                assignedToMe
        );

        return bugService.getBugs(
                userContextProvider.getCurrentUser(),
                projectId,
                filter
        );
    }

    @GetMapping("/bugs/{bugId}")
    public BugResponse getBug(
            @PathVariable UUID bugId
    )  {
        return bugService.getBug(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @PutMapping("/bugs/{bugId}")
    public BugResponse updateBug(
            @PathVariable UUID bugId,
            @Valid @RequestBody BugData data
    )  {
        return BugResponse.mapToResponse(
                bugService.updateBug(
                        userContextProvider.getCurrentUser(),
                        bugId,
                        data
                )
        );
    }

    @PostMapping("/bugs/{bugId}/submit-for-fix")
    public BugResponse submitForFix(
            @PathVariable UUID bugId
    )  {
        return bugService.submitForFix(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @PostMapping("/bugs/{bugId}/start-work")
    public BugResponse startWork(
            @PathVariable UUID bugId
    )  {
        return bugService.startWork(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @PostMapping("/bugs/{bugId}/submit-for-verification")
    public BugResponse submitForVerification(
            @PathVariable UUID bugId
    ) {
        return bugService.submitForVerification(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @PatchMapping("/bugs/{bugId}/deadline")
    public BugResponse setDeadline(
            @PathVariable UUID bugId,
            @RequestBody DeadlineRequest request
    )  {
        return bugService.setDeadline(
                userContextProvider.getCurrentUser(),
                bugId,
                request.deadline()
        );
    }

    @DeleteMapping("/bugs/{bugId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void softDelete(
            @PathVariable UUID bugId
    )  {
        bugService.softDelete(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @GetMapping("/bugs/{bugId}/attachments")
    public List<AttachmentResponse> getAttachments(
            @PathVariable UUID bugId
    ) {
        return bugContentService.getAttachments(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @GetMapping("/bugs/{bugId}/comments")
    public List<CommentResponse> getComments(
            @PathVariable UUID bugId
    ) {
        return bugContentService.getComments(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }

    @GetMapping("/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> downloadAttachment(
            @PathVariable UUID attachmentId
    ) {
        AttachmentDownload download =
                bugContentService.downloadAttachment(
                        userContextProvider.getCurrentUser(),
                        attachmentId
                );

        String disposition = ContentDisposition.attachment()
                .filename(
                        download.fileName(),
                        StandardCharsets.UTF_8
                )
                .build()
                .toString();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(download.resource());
    }

}