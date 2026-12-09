package org.example.bugtracker.repository;

import org.example.bugtracker.entity.ChangeHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ChangeHistoryRepository extends JpaRepository<ChangeHistory, UUID> {
    @EntityGraph(attributePaths = "changedBy")
    List<ChangeHistory> findAllByBugIdOrderByChangedAtDesc(UUID bugId);
    List<ChangeHistory> findAllByReleaseIdOrderByChangedAtDesc(UUID releasedId);
}
