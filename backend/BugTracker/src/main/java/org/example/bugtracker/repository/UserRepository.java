package org.example.bugtracker.repository;

import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsBySystemRole(SystemRole systemRole);

    boolean existsByEmailAndIdNot(String email, UUID id);
}
