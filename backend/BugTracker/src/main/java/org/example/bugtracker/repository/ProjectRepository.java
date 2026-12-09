package org.example.bugtracker.repository;

import jakarta.persistence.LockModeType;
import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Project p WHERE p.id = :id")
    Optional<Project> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
        SELECT p
        FROM ProjectMembership m
        JOIN m.project p
        WHERE m.user.id = :userId
          AND m.status = :status
        ORDER BY p.createdAt DESC
        """)
    List<Project> findAllByUserMembership(
            @Param("userId") UUID userId,
            @Param("status") MembershipStatus status
    );
}
