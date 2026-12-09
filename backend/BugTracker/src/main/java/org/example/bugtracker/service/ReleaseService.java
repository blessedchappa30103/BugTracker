package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.*;
import org.example.bugtracker.entity.*;
import org.example.bugtracker.entity.enums.*;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ReleaseService {
    private final ChangeHistoryRepository changeHistoryRepository;
    private final ValidationService validationService;
    private final ReleaseRepository releaseRepository;
    private final BugFixReleaseRepository bugFixReleaseRepository;
    private final ProjectRepository projectRepository;
    private final BugRepository bugRepository;
    private final UserRepository userRepository;

    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;

    private final EntityManager entityManager;

    public Release planRelease(
            UserContext user,
            UUID projectId,
            ReleaseData data
    ) {
        accessControlService.lockUserForOperation(user);

        Project project = findProjectForUpdate(projectId);

        requireManager(user, project);
        requireActiveProject(project);
        validateReleaseData(data);

        Release release = new Release();

        release.setProject(project);
        release.setName(data.name());
        release.setVersion(data.version());
        release.setDescription(data.description());
        release.setPlannedDate(data.plannedDate());
        release.setStatus(ReleaseStatus.PLANNED);

        Release savedRelease = releaseRepository.save(release);

        changeHistoryService.recordReleaseChange(
                savedRelease,
                findUser(user.userId()),
                "status",
                null,
                ReleaseStatus.PLANNED
        );

        releaseRepository.flush();

        return savedRelease;
    }

    public Release updateRelease(
            UserContext user,
            UUID releaseId,
            ReleaseData data
    ) {
        accessControlService.lockUserForOperation(user);

        Release release = findReleaseForUpdate(releaseId);

        requireManager(user, release.getProject());
        requireActiveProject(release.getProject());
        requirePlannedRelease(release);
        validateReleaseData(data);

        User changedBy = findUser(user.userId());

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "name",
                release.getName(),
                data.name()
        );

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "version",
                release.getVersion(),
                data.version()
        );

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "description",
                release.getDescription(),
                data.description()
        );

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "plannedDate",
                release.getPlannedDate(),
                data.plannedDate()
        );

        release.setName(data.name());
        release.setVersion(data.version());
        release.setDescription(data.description());
        release.setPlannedDate(data.plannedDate());

        releaseRepository.flush();

        return release;
    }

    public BugResponse assignPlannedRelease(
            UserContext user,
            UUID bugId,
            UUID releaseId
    ) {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireManager(user, bug.getProject());
        requireActiveProject(bug.getProject());

        Release release = releaseRepository.findById(releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Release not found"
                ));

        requireSameProject(bug, release);

        entityManager.refresh(
                release,
                LockModeType.PESSIMISTIC_WRITE
        );

        requirePlannedRelease(release);

        UUID oldReleaseId = bug.getPlannedRelease() == null
                ? null
                : bug.getPlannedRelease().getId();

        bug.setPlannedRelease(release);

        changeHistoryService.recordBugChange(
                bug,
                findUser(user.userId()),
                "plannedRelease",
                oldReleaseId,
                release.getId()
        );

        bugRepository.flush();

        return BugResponse.mapToResponse(bug);
    }

    public BugFixRelease addBugToRelease(
            UserContext user,
            UUID releaseId,
            UUID bugId
    ) {
        accessControlService.lockUserForOperation(user);

        Release release = findReleaseForUpdate(releaseId);

        requireManager(user, release.getProject());
        requireActiveProject(release.getProject());
        requirePlannedRelease(release);

        Bug bug = findBugInReleaseProject(bugId, release);

        requireClosedBug(bug);

        if (bugFixReleaseRepository.existsByBugIdAndReleaseId(
                bugId,
                releaseId
        )) {
            throw new IllegalStateException(
                    "Bug is already linked to this release"
            );
        }

        BugFixRelease link = new BugFixRelease();

        link.setBug(bug);
        link.setRelease(release);
        link.setStatus(FixReleaseStatus.PLANNED);

        BugFixRelease savedLink =
                bugFixReleaseRepository.save(link);

        changeHistoryService.recordReleaseChange(
                release,
                findUser(user.userId()),
                "bug." + bugId + ".status",
                null,
                FixReleaseStatus.PLANNED
        );

        bugFixReleaseRepository.flush();

        return savedLink;
    }

    public Release publishRelease(
            UserContext user,
            UUID releaseId
    ) {
        accessControlService.lockUserForOperation(user);

        Release release = findReleaseForUpdate(releaseId);

        requireManager(user, release.getProject());
        requireActiveProject(release.getProject());
        requirePlannedRelease(release);

        List<BugFixRelease> links = bugFixReleaseRepository
                .findAllByReleaseIdAndStatus(
                        releaseId,
                        FixReleaseStatus.PLANNED
                );

        // Повторная проверка всего состава релиза
        for (BugFixRelease link : links) {
            Bug bug = findBugInReleaseProject(
                    link.getBug().getId(),
                    release
            );

            requireClosedBug(bug);
        }

        User changedBy = findUser(user.userId());

        Instant releasedAt = Instant.now();

        release.publish(releasedAt);

        for (BugFixRelease link : links) {
            link.setStatus(FixReleaseStatus.RELEASED);

            changeHistoryService.recordReleaseChange(
                    release,
                    changedBy,
                    "bug." + link.getBug().getId() + ".status",
                    FixReleaseStatus.PLANNED,
                    FixReleaseStatus.RELEASED
            );
        }

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "status",
                ReleaseStatus.PLANNED,
                ReleaseStatus.PUBLISHED
        );

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "releasedAt",
                null,
                releasedAt
        );

        releaseRepository.flush();

        return release;
    }

    public Release cancelRelease(
            UserContext user,
            UUID releaseId
    ) {
        accessControlService.lockUserForOperation(user);

        Release release = findReleaseForUpdate(releaseId);

        requireManager(user, release.getProject());
        requireActiveProject(release.getProject());
        requirePlannedRelease(release);

        User changedBy = findUser(user.userId());

        List<BugFixRelease> links = bugFixReleaseRepository
                .findAllByReleaseIdAndStatus(
                        releaseId,
                        FixReleaseStatus.PLANNED
                );

        for (BugFixRelease link : links) {
            link.setStatus(FixReleaseStatus.CANCELLED);

            changeHistoryService.recordReleaseChange(
                    release,
                    changedBy,
                    "bug." + link.getBug().getId() + ".status",
                    FixReleaseStatus.PLANNED,
                    FixReleaseStatus.CANCELLED
            );
        }

        release.setStatus(ReleaseStatus.CANCELLED);

        changeHistoryService.recordReleaseChange(
                release,
                changedBy,
                "status",
                ReleaseStatus.PLANNED,
                ReleaseStatus.CANCELLED
        );

        releaseRepository.flush();

        return release;
    }

    public BugFixRelease cancelFixRelease(
            UserContext user,
            UUID releaseId,
            UUID bugId
    ) {
        accessControlService.lockUserForOperation(user);

        Release release = findReleaseForUpdate(releaseId);

        requireManager(user, release.getProject());
        requireActiveProject(release.getProject());
        requirePlannedRelease(release);

        BugFixRelease link = bugFixReleaseRepository
                .findByBugIdAndReleaseId(bugId, releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug is not linked to this release"
                ));

        if (link.getStatus() != FixReleaseStatus.PLANNED) {
            throw new IllegalStateException(
                    "Only planned release links can be cancelled"
            );
        }

        link.setStatus(FixReleaseStatus.CANCELLED);

        changeHistoryService.recordReleaseChange(
                release,
                findUser(user.userId()),
                "bug." + bugId + ".status",
                FixReleaseStatus.PLANNED,
                FixReleaseStatus.CANCELLED
        );

        bugFixReleaseRepository.flush();

        return link;
    }

    @Transactional(readOnly = true)
    public ReleaseDetails getRelease(
            UserContext user,
            UUID releaseId
    ) {
        Release release = releaseRepository.findById(releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Release not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        release.getProject().getId()
                )
        );

        List<BugFixReleaseResponse> links =
                bugFixReleaseRepository
                        .findAllByReleaseIdAndStatusNot(
                                releaseId,
                                FixReleaseStatus.CANCELLED
                        )
                        .stream()
                        .map(BugFixReleaseResponse::mapToResponse)
                        .toList();

        return new ReleaseDetails(
                ReleaseResponse.mapToResponse(release),
                links
        );
    }

    @Transactional(readOnly = true)
    public List<Release> getReleases(
            UserContext user,
            UUID projectId
    ) {
        if (!projectRepository.existsById(projectId)) {
            throw new EntityNotFoundException(
                    "Project not found"
            );
        }

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        projectId
                )
        );

        return releaseRepository.findAllByProjectId(projectId);
    }

    private Project findProjectForUpdate(UUID projectId) {
        Project project = projectRepository
                .findByIdForUpdate(projectId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Project not found"
                ));

        entityManager.refresh(
                project,
                LockModeType.PESSIMISTIC_WRITE
        );

        return project;
    }

    private Release findReleaseForUpdate(UUID releaseId) {
        Release existingRelease = releaseRepository
                .findById(releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Release not found"
                ));

        findProjectForUpdate(
                existingRelease.getProject().getId()
        );

        Release release = releaseRepository
                .findByIdForUpdate(releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Release not found"
                ));

        entityManager.refresh(
                release,
                LockModeType.PESSIMISTIC_WRITE
        );

        return release;
    }

    private Bug findBugForUpdate(UUID bugId) {
        Bug existingBug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        findProjectForUpdate(
                existingBug.getProject().getId()
        );

        return lockBug(bugId);
    }

    private Bug lockBug(UUID bugId) {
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

    private Bug findBugInReleaseProject(
            UUID bugId,
            Release release
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        requireSameProject(bug, release);

        return lockBug(bugId);
    }

    private void requireSameProject(
            Bug bug,
            Release release
    ) {
        if (!bug.getProject().getId().equals(
                release.getProject().getId()
        )) {
            throw new IllegalArgumentException(
                    "Bug and release must belong to the same project"
            );
        }
    }

    private void requireManager(
            UserContext user,
            Project project
    ) {
        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        project.getId(),
                        ProjectRole.MANAGER
                )
        );
    }

    private void requireAccess(AccessDecision decision) {
        if (!decision.allowed()) {
            throw new AccessDeniedException(decision.reason());
        }
    }

    private void requireActiveProject(Project project) {
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is not active"
            );
        }
    }

    private void requirePlannedRelease(Release release) {
        if (release.getStatus() != ReleaseStatus.PLANNED) {
            throw new IllegalStateException(
                    "Release must be in PLANNED status"
            );
        }
    }

    private void requireClosedBug(Bug bug) {
        if (bug.getStatus() != BugStatus.CLOSED) {
            throw new IllegalStateException(
                    "Only closed bugs can be included in a release"
            );
        }
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "User not found"
                ));
    }

    @Transactional(readOnly = true)
    public List<ChangeHistoryResponse> getReleaseHistory(
            UserContext user,
            UUID releaseId
    ) {
        Release release = releaseRepository
                .findById(releaseId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Release not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        release.getProject().getId()
                )
        );

        return changeHistoryRepository
                .findAllByReleaseIdOrderByChangedAtDesc(releaseId)
                .stream()
                .map(ChangeHistoryResponse::mapToResponse)
                .toList();
    }

    private void validateReleaseData(ReleaseData data) {

        ValidationResult result =
                validationService.validateReleaseData(data);

        if (!result.valid()) {
            throw new IllegalArgumentException(result.reason());
        }
    }
}