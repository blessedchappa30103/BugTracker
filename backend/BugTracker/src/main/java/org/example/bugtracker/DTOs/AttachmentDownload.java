package org.example.bugtracker.DTOs;

import org.springframework.core.io.Resource;

public record AttachmentDownload(
        Resource resource,
        String fileName
) {
}