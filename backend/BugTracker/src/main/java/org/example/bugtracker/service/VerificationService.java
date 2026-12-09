package org.example.bugtracker.service;


import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.BugResponse;
import org.example.bugtracker.DTOs.VerificationData;
import org.example.bugtracker.DTOs.VerificationResponse;
import org.example.bugtracker.entity.*;
import org.example.bugtracker.entity.enums.AssignmentStatus;
import org.example.bugtracker.entity.enums.BugStatus;
import org.example.bugtracker.entity.enums.ProjectRole;
import org.example.bugtracker.entity.enums.ProjectStatus;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class VerificationService {

    private final VerificationRepository verificationRepository;
    private final BugRepository bugRepository;
    private final ProjectRepository projectRepository;
    private final AssignmentRepository assignmentRepository;
    private final UserRepository userRepository;
    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;
    private final EntityManager entityManager;

    public BugResponse verifyFix(
            UserContext user,
            UUID bugId,
            VerificationData data
    ) throws AccessDeniedException {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        bug.getProject().getId(),
                        ProjectRole.TESTER
                )
        );

        requireActiveProject(bug.getProject());

        if (bug.getStatus() != BugStatus.ON_VERIFICATION) {
            throw new IllegalStateException(
                    "Bug is not awaiting verification"
            );
        }

        if (data == null || data.result() == null) {
            throw new IllegalArgumentException(
                    "Verification result is required"
            );
        }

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

        User tester = findUser(user.userId());

        Verification verification = new Verification(
                data.result(),
                data.comment(),
                bug,
                tester
        );

        verificationRepository.save(verification);

        BugStatus oldStatus = bug.getStatus();

        switch (data.result()) {

            case FIXED -> {

                bug.transitionTo(BugStatus.CLOSED);

                assignment.setStatus(
                        AssignmentStatus.COMPLETED
                );

                assignment.setEndedAt(Instant.now());

                changeHistoryService.recordBugChange(
                        bug,
                        tester,
                        "assignmentStatus",
                        AssignmentStatus.ACTIVE,
                        AssignmentStatus.COMPLETED
                );
            }

            case NOT_FIXED -> {
                bug.transitionTo(BugStatus.IN_PROGRESS);
            }
        }

        changeHistoryService.recordBugChange(
                bug,
                tester,
                "status",
                oldStatus,
                bug.getStatus()
        );

        bugRepository.flush();

        return BugResponse.mapToResponse(bug);
    }

    private Bug findBugForUpdate(UUID bugId) {

        Bug existing = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Bug not found"
                        )
                );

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

        Bug bug = bugRepository.findByIdForUpdate(bugId)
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

    private void requireAccess(AccessDecision decision) throws AccessDeniedException {
        if (!decision.allowed()) {
            throw new AccessDeniedException(
                    decision.reason()
            );
        }
    }

    @Transactional(readOnly = true)
    public List<VerificationResponse> getVerifications(
            UserContext user,
            UUID bugId
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        return verificationRepository
                .findAllByBugIdOrderByVerifiedAtDesc(bugId)
                .stream()
                .map(VerificationResponse::mapToResponse)
                .toList();
    }

    private void requireActiveProject(Project project) {
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is archived"
            );
        }
    }
}