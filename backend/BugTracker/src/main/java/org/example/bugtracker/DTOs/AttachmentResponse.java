package org.example.bugtracker.DTOs;

import org.example.bugtracker.entity.Attachment;

import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(
        UUID id,
        UUID bugId,
        UUID uploadedById,
        String uploadedByFullName,
        String fileName,
        String contentType,
        long fileSize,
        Instant uploadedAt
) {
    public static AttachmentResponse mapToResponse(
            Attachment attachment
    ) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getBug().getId(),
                attachment.getUploadedBy().getId(),
                attachment.getUploadedBy().getFullName(),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getFileSize(),
                attachment.getUploadedAt()
        );
    }
}