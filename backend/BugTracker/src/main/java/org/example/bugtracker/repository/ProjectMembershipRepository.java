package org.example.bugtracker.repository;

import org.example.bugtracker.entity.ProjectMembership;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.example.bugtracker.entity.enums.ProjectRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMembershipRepository extends JpaRepository<ProjectMembership, UUID> {
    Optional<ProjectMembership> findByUserIdAndProjectIdAndStatus(UUID userId, UUID projectId, MembershipStatus status);
    Optional<ProjectMembership> findByProjectIdAndRoleAndStatus(UUID projectId, ProjectRole role, MembershipStatus status);
    @EntityGraph(attributePaths = "user")
    List<ProjectMembership> findAllByProjectIdAndStatus(UUID projectId, MembershipStatus status);
}
