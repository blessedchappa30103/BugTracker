package org.example.bugtracker.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.example.bugtracker.entity.enums.SystemRole;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name="users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name="full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "email", unique = true, length = 150, nullable = false)
    private String email;

    @Column(name="created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name="is_active", nullable = false)
    private boolean active = true;

    @Column(name="password_hash", nullable = false)
    private String credential;

    @Column(name = "access_created_at", nullable = false, updatable = false)
    private Instant accessCreatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_role", nullable = false, length = 30)
    private SystemRole systemRole = SystemRole.USER;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name="is_locked", nullable = false)
    private boolean locked = false;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if(accessCreatedAt == null){
            accessCreatedAt = Instant.now();
        }
    }
}
