package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Comment;

import java.time.Instant;
import java.util.UUID;

public record CommentResponse(
        UUID id,
        UUID bugId,
        UUID authorId,
        String authorFullName,
        String content,
        Instant createdAt,
        Instant updatedAt
) {
    public static CommentResponse mapToResponse(
            Comment comment
    ) {
        return new CommentResponse(
                comment.getId(),
                comment.getBug().getId(),
                comment.getAuthor().getId(),
                comment.getAuthor().getFullName(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt()
        );
    }
}