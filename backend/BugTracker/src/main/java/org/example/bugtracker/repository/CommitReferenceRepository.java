package org.example.bugtracker.repository;

import org.example.bugtracker.entity.CommitReference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CommitReferenceRepository extends JpaRepository<CommitReference, UUID> {
    List<CommitReference> findAllByBugIdOrderByAddedAtAsc(UUID bugId);
}
