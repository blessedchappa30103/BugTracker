package org.example.bugtracker.repository;

import org.example.bugtracker.entity.BugFixRelease;
import org.example.bugtracker.entity.enums.FixReleaseStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BugFixReleaseRepository extends JpaRepository<BugFixRelease, UUID> {
    boolean existsByBugIdAndReleaseId(UUID bugId, UUID releaseId);
    Optional<BugFixRelease> findByBugIdAndReleaseId(UUID bugId, UUID releaseId);
    List<BugFixRelease> findAllByReleaseIdAndStatus(UUID releaseId, FixReleaseStatus status);
    List<BugFixRelease> findAllByReleaseIdAndStatusNot(UUID releaseId, FixReleaseStatus status);
    List<BugFixRelease> findAllByReleaseId(UUID releaseId);
}
