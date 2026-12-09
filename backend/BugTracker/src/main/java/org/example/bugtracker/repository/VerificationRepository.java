package org.example.bugtracker.repository;

import org.example.bugtracker.entity.Verification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VerificationRepository
        extends JpaRepository<Verification, UUID> {

    List<Verification> findAllByBugIdOrderByVerifiedAtDesc(
            UUID bugId
    );
}
