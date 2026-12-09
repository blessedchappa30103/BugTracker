package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.bugtracker.entity.enums.CommitReferenceType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name="commit_references")
public class CommitReference {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private CommitReferenceType type;

    @Column(name="url", nullable = false)
    private String url;

    @Column(name="description")
    private String description;

    @Column(name = "added_at", nullable = false, updatable = false)
    private Instant addedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="creator_id", nullable = false)
    private User creator;

    @PrePersist
    protected void onCreate(){
        if(addedAt == null){
            addedAt = Instant.now();
        }
    }
}
