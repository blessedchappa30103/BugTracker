package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.CommitReferenceResponse;
import org.example.bugtracker.DTOs.ReferenceData;
import org.example.bugtracker.entity.*;
import org.example.bugtracker.entity.enums.*;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CommitReferenceService {

    private final CommitReferenceRepository commitReferenceRepository;
    private final BugRepository bugRepository;
    private final ProjectRepository projectRepository;
    private final AssignmentRepository assignmentRepository;
    private final UserRepository userRepository;

    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;

    private final EntityManager entityManager;

    public CommitReference addReference(
            UserContext user,
            UUID bugId,
            ReferenceData data
    ) {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireReferenceAccess(user, bug);
        validateReferenceData(data);

        User creator = findUser(user.userId());

        CommitReference reference = new CommitReference();

        reference.setBug(bug);
        reference.setCreator(creator);
        reference.setType(data.type());
        reference.setUrl(data.url());
        reference.setDescription(data.description());

        CommitReference savedReference =
                commitReferenceRepository.save(reference);

        String field = "reference." + savedReference.getId();

        changeHistoryService.recordBugChange(
                bug,
                creator,
                field + ".type",
                null,
                savedReference.getType()
        );

        changeHistoryService.recordBugChange(
                bug,
                creator,
                field + ".url",
                null,
                savedReference.getUrl()
        );

        changeHistoryService.recordBugChange(
                bug,
                creator,
                field + ".description",
                null,
                savedReference.getDescription()
        );

        commitReferenceRepository.flush();

        return savedReference;
    }

    public CommitReferenceResponse updateReference(
            UserContext user,
            UUID refId,
            ReferenceData data
    ) {
        accessControlService.lockUserForOperation(user);

        CommitReference reference = commitReferenceRepository
                .findById(refId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Commit reference not found"
                ));

        Bug bug = findBugForUpdate(
                reference.getBug().getId()
        );

        entityManager.refresh(
                reference,
                LockModeType.PESSIMISTIC_WRITE
        );

        requireReferenceAccess(user, bug);
        validateReferenceData(data);

        User changedBy = findUser(user.userId());

        String field = "reference." + reference.getId();

        changeHistoryService.recordBugChange(
                bug,
                changedBy,
                field + ".type",
                reference.getType(),
                data.type()
        );

        changeHistoryService.recordBugChange(
                bug,
                changedBy,
                field + ".url",
                reference.getUrl(),
                data.url()
        );

        changeHistoryService.recordBugChange(
                bug,
                changedBy,
                field + ".description",
                reference.getDescription(),
                data.description()
        );

        reference.setType(data.type());
        reference.setUrl(data.url());
        reference.setDescription(data.description());

        commitReferenceRepository.flush();

        return CommitReferenceResponse.mapToResponse(reference);
    }

    private void requireReferenceAccess(
            UserContext user,
            Bug bug
    ) {
        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        bug.getProject().getId(),
                        ProjectRole.DEVELOPER
                )
        );

        if (bug.getProject().getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is not active"
            );
        }

        if (bug.getStatus() != BugStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Bug must be in IN_PROGRESS status"
            );
        }

        Assignment assignment = assignmentRepository
                .findByBugIdAndStatus(
                        bug.getId(),
                        AssignmentStatus.ACTIVE
                )
                .orElseThrow(() -> new IllegalStateException(
                        "Bug has no active assignment"
                ));

        if (!assignment.getExecutor().getId().equals(user.userId())) {
            throw new AccessDeniedException(
                    "Only assigned developer can manage references"
            );
        }
    }

    private void validateReferenceData(ReferenceData data) {
        if (data == null || data.type() == null) {
            throw new IllegalArgumentException(
                    "Reference type is required"
            );
        }

        if (data.url() == null
                || data.url().isBlank()
                || data.url().length() > 255) {
            throw new IllegalArgumentException(
                    "Invalid reference URL"
            );
        }

        if (data.description() != null
                && data.description().length() > 255) {
            throw new IllegalArgumentException(
                    "Reference description is too long"
            );
        }

        URI uri;

        try {
            uri = URI.create(data.url());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Invalid reference URL", e
            );
        }

        String scheme = uri.getScheme();

        if (scheme == null
                || (!scheme.equalsIgnoreCase("http")
                && !scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null
                || uri.getUserInfo() != null) {
            throw new IllegalArgumentException(
                    "Reference must be a valid HTTP or HTTPS URL"
            );
        }
    }

    private Bug findBugForUpdate(UUID bugId) {
        Bug existingBug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        UUID projectId = existingBug.getProject().getId();

        Project project = projectRepository
                .findByIdForUpdate(projectId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Project not found"
                ));

        entityManager.refresh(
                project,
                LockModeType.PESSIMISTIC_WRITE
        );

        Bug bug = bugRepository
                .findByIdForUpdate(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        entityManager.refresh(
                bug,
                LockModeType.PESSIMISTIC_WRITE
        );

        if (bug.getDeletedAt() != null) {
            throw new EntityNotFoundException("Bug not found");
        }

        return bug;
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "User not found"
                ));
    }

    @Transactional(readOnly = true)
    public List<CommitReferenceResponse> getReferences(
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

        return commitReferenceRepository
                .findAllByBugIdOrderByAddedAtAsc(bugId)
                .stream()
                .map(CommitReferenceResponse::mapToResponse)
                .toList();
    }

    private void requireAccess(AccessDecision decision) {
        if (!decision.allowed()) {
            throw new AccessDeniedException(decision.reason());
        }
    }
}