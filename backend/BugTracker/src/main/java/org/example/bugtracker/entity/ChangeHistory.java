package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "change_history")
public class ChangeHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(
            name = "field_name",
            nullable = false,
            updatable = false
    )
    private String fieldName;

    @Column(
            name = "old_value",
            columnDefinition = "TEXT",
            updatable = false
    )
    private String oldValue;

    @Column(
            name = "new_value",
            columnDefinition = "TEXT",
            updatable = false
    )
    private String newValue;

    @Column(
            name = "changed_at",
            nullable = false,
            updatable = false
    )
    private Instant changedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "changed_by_id",
            nullable = false,
            updatable = false
    )
    private User changedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bug_id", updatable = false)
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "release_id", updatable = false)
    private Release release;

    public ChangeHistory(
            String fieldName,
            String oldValue,
            String newValue,
            User changedBy,
            Bug bug,
            Release release
    ) {
        if ((bug == null) == (release == null)) {
            throw new IllegalArgumentException(
                    "Exactly one history target is required"
            );
        }

        if (changedBy == null) {
            throw new IllegalArgumentException(
                    "Change author is required"
            );
        }

        if (fieldName == null || fieldName.isBlank()) {
            throw new IllegalArgumentException(
                    "Field name is required"
            );
        }

        this.fieldName = fieldName;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.changedBy = changedBy;
        this.bug = bug;
        this.release = release;
        this.changedAt = Instant.now();
    }
}
