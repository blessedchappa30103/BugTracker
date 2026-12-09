package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.ProjectMembership;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.example.bugtracker.entity.enums.ProjectRole;
import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.repository.ProjectMembershipRepository;
import org.example.bugtracker.repository.ProjectRepository;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessControlService {
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUserForOperation(UserContext user) {
        lockUser(user.userId(), LockModeType.PESSIMISTIC_READ);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUsersForOperation(UserContext user, UUID targetId) {
        lockUsers(user.userId(), targetId, LockModeType.PESSIMISTIC_READ);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUsersForAccountUpdate(UserContext user, UUID targetId) {
        lockUsers(user.userId(), targetId, LockModeType.PESSIMISTIC_WRITE);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<User> lockUserForUpdate(UUID userId) {
        return lockUser(userId, LockModeType.PESSIMISTIC_WRITE);
    }

    private void lockUsers(UUID actorId, UUID targetId, LockModeType targetMode) {
        int order = actorId.compareTo(targetId);
        if (order < 0) {
            lockUser(actorId, LockModeType.PESSIMISTIC_READ);
            lockUser(targetId, targetMode);
        } else if (order > 0) {
            lockUser(targetId, targetMode);
            lockUser(actorId, LockModeType.PESSIMISTIC_READ);
        } else {
            lockUser(actorId, targetMode);
        }
    }

    private Optional<User> lockUser(UUID userId, LockModeType lockMode) {
        return userRepository.findById(userId).map(user -> {
            entityManager.refresh(user, lockMode);
            return user;
        });
    }

    public AccessDecision checkProjectRole(UserContext user, UUID projectId, ProjectRole role){
        return checkActiveUserRole(user.userId(), projectId, role);
    }

    public AccessDecision checkActiveUserRole(UUID userId, UUID projectId, ProjectRole role){
        if(role==null){
            return AccessDecision.deny("Project role is required");
        }
        return checkMembership(userId, projectId, role);
    }

    public AccessDecision checkProjectMember(UserContext user, UUID projectId){
        return checkMembership(user.userId(), projectId, null);
    }

    public AccessDecision checkMembership(UUID userId, UUID projectId, ProjectRole role){
        User user = userRepository.findById(userId).orElse(null);
        AccessDecision decision = checkUser(user);
        if(!decision.allowed()) return decision;
        Project project = projectRepository.findById(projectId).orElse(null);
        if(project == null) return AccessDecision.deny("Project not found");
        ProjectMembership membership = projectMembershipRepository.findByUserIdAndProjectIdAndStatus(userId, projectId, MembershipStatus.ACTIVE).orElse(null);
        if(membership == null) return AccessDecision.deny("Active project membership is required");
        if(role != null&& membership.getRole()!=role){
            return AccessDecision.deny("Insufficient project role");
        }
        return AccessDecision.allow();
    }

    public AccessDecision checkGlobalAdmin(UserContext user){
        User currentUser = userRepository.findById(user.userId()).orElse(null);
        AccessDecision decision = checkUser(currentUser);
        if(!decision.allowed()) return decision;
        if(currentUser.getSystemRole() != SystemRole.GLOBAL_ADMIN) return AccessDecision.deny("Global administrator role is required");
        return AccessDecision.allow();
    }

    private AccessDecision checkUser(User user){
        if(user == null) return AccessDecision.deny("User not found");
        if(!user.isActive()) return AccessDecision.deny("User is inactive");
        if(user.isLocked()) return AccessDecision.deny("User is locked");
        return AccessDecision.allow();
    }
}
