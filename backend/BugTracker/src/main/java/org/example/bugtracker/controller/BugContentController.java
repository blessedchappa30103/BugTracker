package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.AttachmentResponse;
import org.example.bugtracker.DTOs.ChangeHistoryResponse;
import org.example.bugtracker.DTOs.CommentRequest;
import org.example.bugtracker.DTOs.CommentResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.BugContentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BugContentController {

    private final BugContentService bugContentService;
    private final UserContextProvider userContextProvider;

    @PostMapping("/bugs/{bugId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse addComment(
            @PathVariable UUID bugId,
            @Valid @RequestBody CommentRequest request
    ){
        return CommentResponse.mapToResponse(
                bugContentService.addComment(
                        userContextProvider.getCurrentUser(),
                        bugId,
                        request.content()
                )
        );
    }

    @PutMapping("/comments/{commentId}")
    public CommentResponse editComment(
            @PathVariable UUID commentId,
            @Valid @RequestBody CommentRequest request
    )  {
        return CommentResponse.mapToResponse(
                bugContentService.editComment(
                        userContextProvider.getCurrentUser(),
                        commentId,
                        request.content()
                )
        );
    }

    @PostMapping(
            value = "/bugs/{bugId}/attachments",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @ResponseStatus(HttpStatus.CREATED)
    public AttachmentResponse addAttachment(
            @PathVariable UUID bugId,
            @RequestPart("file") MultipartFile file
    )  {
        return AttachmentResponse.mapToResponse(
                bugContentService.addAttachment(
                        userContextProvider.getCurrentUser(),
                        bugId,
                        file
                )
        );
    }

    @GetMapping("/bugs/{bugId}/history")
    public List<ChangeHistoryResponse> viewHistory(
            @PathVariable UUID bugId
    )  {
        return bugContentService.viewHistory(
                userContextProvider.getCurrentUser(),
                bugId
        );
    }
}