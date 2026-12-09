package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.example.bugtracker.entity.enums.VerificationResult;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "verifications")
public class Verification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "result",
            nullable = false,
            updatable = false
    )
    private VerificationResult result;

    @Column(
            name = "comment",
            columnDefinition = "TEXT",
            updatable = false
    )
    private String comment;

    @Column(
            name = "verified_at",
            nullable = false,
            updatable = false
    )
    private Instant verifiedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "bug_id",
            nullable = false,
            updatable = false
    )
    private Bug bug;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "tester_id",
            nullable = false,
            updatable = false
    )
    private User tester;

    public Verification(
            VerificationResult result,
            String comment,
            Bug bug,
            User tester
    ) {
        if (result == null) {
            throw new IllegalArgumentException(
                    "Verification result is required"
            );
        }

        if (bug == null || tester == null) {
            throw new IllegalArgumentException(
                    "Bug and tester are required"
            );
        }

        this.result = result;
        this.comment = comment;
        this.bug = bug;
        this.tester = tester;
        this.verifiedAt = Instant.now();
    }
}
