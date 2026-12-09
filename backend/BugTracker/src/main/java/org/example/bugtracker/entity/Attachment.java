package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "attachments")
public class Attachment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name="file_name", nullable = false)
    private String fileName;

    @Column(name = "file_ref", nullable = false)
    private UUID fileRef;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name="file_size", nullable = false)
    private long fileSize;

    @Column(name="uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_id", nullable = false)
    private User uploadedBy;

    @PrePersist
    protected void onCreate(){
        if(uploadedAt==null){
            uploadedAt = Instant.now();
        }
    }
}
