package org.example.bugtracker.repository;

import org.example.bugtracker.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {
    List<Attachment> findAllByBugIdOrderByUploadedAtAsc(UUID bugId);
}
