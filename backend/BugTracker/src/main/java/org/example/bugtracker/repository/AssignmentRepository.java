package org.example.bugtracker.repository;

import org.example.bugtracker.entity.Assignment;
import org.example.bugtracker.entity.enums.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {
    Optional<Assignment> findByBugIdAndStatus(UUID bugId, AssignmentStatus status);
    boolean existsByBugIdAndStatus(UUID bugId, AssignmentStatus status);
    List<Assignment> findAllByBugIdOrderByAssignedAtDesc(UUID bugId);
}
