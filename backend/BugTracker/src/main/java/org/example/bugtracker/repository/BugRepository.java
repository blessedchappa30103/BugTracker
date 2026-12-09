package org.example.bugtracker.repository;

import jakarta.persistence.LockModeType;
import org.example.bugtracker.entity.Bug;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BugRepository extends JpaRepository<Bug, UUID>, JpaSpecificationExecutor<Bug> {
    Optional<Bug> findByIdAndDeletedAtIsNull(UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT b FROM Bug b
    WHERE b.id = :id
    AND b.deletedAt IS NULL
""")
    Optional<Bug> findByIdForUpdate(@Param("id") UUID id);
}
