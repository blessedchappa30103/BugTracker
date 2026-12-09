package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.bugtracker.entity.enums.FixReleaseStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name="bug_fix_release", uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_bug_fix_release_bug_release",
                columnNames = {"bug_id", "release_id"}
        )
})
public class BugFixRelease {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name="release_notes", columnDefinition = "TEXT")
    private String releaseNotes;

    @Enumerated(EnumType.STRING)
    @Column(name="status", nullable = false)
    private FixReleaseStatus status = FixReleaseStatus.PLANNED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="bug_id", nullable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="release_id", nullable = false)
    private Release release;

    @PrePersist
    protected void onCreate(){
        if(createdAt == null){
            createdAt = Instant.now();
        }
    }
}
