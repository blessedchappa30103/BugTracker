package org.example.bugtracker.repository;

import jakarta.persistence.LockModeType;
import org.example.bugtracker.entity.Release;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReleaseRepository extends JpaRepository<Release, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Release r WHERE r.id = :id")
    Optional<Release> findByIdForUpdate(@Param("id") UUID id);

    List<Release> findAllByProjectId(UUID projectId);
}
