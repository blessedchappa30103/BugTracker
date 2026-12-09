package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.bugtracker.entity.enums.ReleaseStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name="releases")
public class Release {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name="name", nullable = false)
    private String name;

    @Column(name="version", nullable = false)
    private String version;

    @Column(name="description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ReleaseStatus status = ReleaseStatus.PLANNED;

    @Column(name = "planned_date")
    private Instant plannedDate;

    @Column(name = "released_at")
    private Instant releasedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    public void publish(Instant at){
        if(status != ReleaseStatus.PLANNED){
            throw new IllegalStateException("");
        }
        if(at == null){
            throw new IllegalArgumentException("");
        }
        this.status = ReleaseStatus.PUBLISHED;
        this.releasedAt = at;
    }
}
