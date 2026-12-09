package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.bugtracker.entity.enums.BugPriority;
import org.example.bugtracker.entity.enums.BugStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "bugs")
public class Bug {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name="title", nullable = false)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name="steps_to_reproduce", nullable = false, columnDefinition = "TEXT")
    private String stepsToReproduce = "";

    @Column(name="expected_result", nullable = false, columnDefinition = "TEXT")
    private String expectedResult = "";

    @Column(name="actual_result", nullable = false, columnDefinition = "TEXT")
    private String actualResult = "";

    @Enumerated(EnumType.STRING)
    @Column(name="status", nullable = false)
    private BugStatus status = BugStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false)
    private BugPriority priority;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name="deadline")
    private Instant deadline;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "planned_release_id", nullable = true)
    private Release plannedRelease;

    @PrePersist
    protected void onCreate(){
        Instant now = Instant.now();
        if (createdAt == null){
            createdAt = now;
        }
        if(updatedAt==null){
            updatedAt = now;
        }
    }
    @PreUpdate
    protected void onUpdate(){
        updatedAt = Instant.now();
    }
    public void transitionTo(BugStatus next){
        if (next==null){
            throw new IllegalArgumentException("");
        }

        boolean allowed = switch (status){
            case OPEN -> next == BugStatus.PLANNED;
            case  PLANNED -> next == BugStatus.IN_PROGRESS;
            case IN_PROGRESS -> next == BugStatus.ON_VERIFICATION;
            case ON_VERIFICATION -> next == BugStatus.CLOSED || next == BugStatus.IN_PROGRESS;
            case CLOSED -> false;
        };
        if(!allowed){
            throw new IllegalStateException("");
        }
        this.status = next;

    }
}
