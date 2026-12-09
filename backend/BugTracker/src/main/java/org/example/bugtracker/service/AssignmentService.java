package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.AssignmentResponse;
import org.example.bugtracker.entity.Assignment;
import org.example.bugtracker.entity.Bug;
import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.AssignmentStatus;
import org.example.bugtracker.entity.enums.BugStatus;
import org.example.bugtracker.entity.enums.ProjectRole;
import org.example.bugtracker.entity.enums.ProjectStatus;
import org.example.bugtracker.repository.AssignmentRepository;
import org.example.bugtracker.repository.BugRepository;
import org.example.bugtracker.repository.ProjectRepository;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final BugRepository bugRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;
    private final EntityManager entityManager;

    public Assignment assignExecutor(
            UserContext user,
            UUID bugId,
            UUID executorId
    )   {
        Bug existing = findBug(bugId);
        UUID projectId = existing.getProject().getId();
        if (executorId != null) {
            requireManager(user, projectId);
            accessControlService.lockUsersForOperation(user, executorId);
        } else {
            accessControlService.lockUserForOperation(user);
        }

        Bug bug = findBugForUpdate(existing);
        requireManager(user, projectId);

        requireActiveProject(bug.getProject());
        requirePlannedBug(bug);

        if (assignmentRepository.existsByBugIdAndStatus(
                bugId,
                AssignmentStatus.ACTIVE
        )) {
            throw new IllegalStateException(
                    "Bug already has an active assignment"
            );
        }

        if (executorId == null) {
            throw new IllegalArgumentException(
                    "Executor is required"
            );
        }

        if (bug.getAuthor().getId().equals(executorId)) {
            throw new IllegalArgumentException(
                    "Bug author cannot be its executor"
            );
        }

        requireAccess(
                accessControlService.checkActiveUserRole(
                        executorId,
                        projectId,
                        ProjectRole.DEVELOPER
                )
        );

        User manager = findUser(user.userId());
        User executor = findUser(executorId);

        Assignment assignment = new Assignment();

        assignment.setBug(bug);
        assignment.setExecutor(executor);
        assignment.setAssignedBy(manager);
        assignment.setStatus(AssignmentStatus.ACTIVE);

        Assignment savedAssignment =
                assignmentRepository.save(assignment);

        changeHistoryService.recordBugChange(
                bug,
                manager,
                "executor",
                null,
                executorId
        );

        return savedAssignment;
    }

    public AssignmentResponse cancelAssignment(
            UserContext user,
            UUID bugId
    )   {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(findBug(bugId));
        requireManager(user, bug.getProject().getId());

        requireActiveProject(bug.getProject());
        requirePlannedBug(bug);

        Assignment assignment = assignmentRepository
                .findByBugIdAndStatus(
                        bugId,
                        AssignmentStatus.ACTIVE
                )
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Bug has no active assignment"
                        )
                );

        User manager = findUser(user.userId());

        assignment.setStatus(AssignmentStatus.CANCELLED);
        assignment.setEndedAt(Instant.now());

        changeHistoryService.recordBugChange(
                bug,
                manager,
                "executor",
                assignment.getExecutor().getId(),
                null
        );

        changeHistoryService.recordBugChange(
                bug,
                manager,
                "assignmentStatus",
                AssignmentStatus.ACTIVE,
                AssignmentStatus.CANCELLED
        );

        return AssignmentResponse.mapToResponse(assignment);
    }

    private Bug findBug(UUID bugId) {
        return bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Bug not found"
                        )
                );
    }

    private Bug findBugForUpdate(Bug existing) {
        Project project = projectRepository
                .findByIdForUpdate(
                        existing.getProject().getId()
                )
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Project not found"
                        )
                );

        entityManager.refresh(
                project,
                LockModeType.PESSIMISTIC_WRITE
        );

        Bug bug = bugRepository.findByIdForUpdate(existing.getId())
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Bug not found"
                        )
                );

        entityManager.refresh(
                bug,
                LockModeType.PESSIMISTIC_WRITE
        );

        if (bug.getDeletedAt() != null) {
            throw new EntityNotFoundException(
                    "Bug not found"
            );
        }

        return bug;
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "User not found"
                        )
                );
    }

    private void requireAccess(AccessDecision decision)   {
        if (!decision.allowed()) {
            throw new AccessDeniedException(
                    decision.reason()
            );
        }
    }

    private void requireManager(UserContext user, UUID projectId) {
        requireAccess(accessControlService.checkProjectRole(user, projectId, ProjectRole.MANAGER));
    }

    private void requireActiveProject(Project project) {
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is archived"
            );
        }
    }
    @Transactional(readOnly = true)
    public Optional<AssignmentResponse> getCurrentAssignment(
            UserContext user,
            UUID bugId
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Bug not found")
                );

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        return assignmentRepository
                .findByBugIdAndStatus(
                        bugId,
                        AssignmentStatus.ACTIVE
                )
                .map(AssignmentResponse::mapToResponse);
    }

    private void requirePlannedBug(Bug bug) {
        if (bug.getStatus() != BugStatus.PLANNED) {
            throw new IllegalStateException(
                    "Bug must be in PLANNED status"
            );
        }
    }
}
