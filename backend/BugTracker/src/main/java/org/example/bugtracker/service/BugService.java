package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.BugData;
import org.example.bugtracker.DTOs.BugFilter;
import org.example.bugtracker.DTOs.BugResponse;
import org.example.bugtracker.DTOs.ValidationResult;
import org.example.bugtracker.entity.*;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.*;
import jakarta.persistence.criteria.Predicate;

@Service
@RequiredArgsConstructor
@Transactional
public class BugService {
    private final EntityManager entityManager;
    private final ValidationService validationService;
    private final BugRepository bugRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final AssignmentRepository assignmentRepository;
    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;

    public Bug createBug(
            UserContext user,
            UUID projectId,
            BugData data
    )   {
        accessControlService.lockUserForOperation(user);

        Project project = findProjectForUpdate(projectId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        projectId,
                        ProjectRole.TESTER
                )
        );

        requireActiveProject(project);
        validateBugData(data);

        if (data.deadline() != null) {
            throw new AccessDeniedException(
                    "Only manager can set deadline"
            );
        }

        User author = findUser(user.userId());

        Bug bug = new Bug();

        bug.setProject(project);
        bug.setAuthor(author);
        bug.setTitle(data.title().trim());
        bug.setDescription(data.description());
        bug.setPriority(data.priority());

        bug.setStepsToReproduce(
                emptyIfNull(data.stepsToReproduce())
        );

        bug.setExpectedResult(
                emptyIfNull(data.expectedResult())
        );

        bug.setActualResult(
                emptyIfNull(data.actualResult())
        );

        Bug savedBug = bugRepository.save(bug);

        changeHistoryService.recordBugChange(
                savedBug,
                author,
                "status",
                null,
                savedBug.getStatus()
        );

        return savedBug;
    }
    public Bug updateBug(
            UserContext user,
            UUID bugId,
            BugData data
    )   {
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
        requireStatus(bug, BugStatus.OPEN);

        if (!bug.getAuthor().getId().equals(user.userId())) {
            throw new AccessDeniedException(
                    "Only author can update bug"
            );
        }

        validateBugData(data);

        if (data.deadline() != null
                && !Objects.equals(
                bug.getDeadline(),
                data.deadline()
        )) {
            throw new AccessDeniedException(
                    "Only manager can change deadline"
            );
        }

        User actor = findUser(user.userId());

        String title = data.title().trim();
        String description = data.description();

        String steps = emptyIfNull(
                data.stepsToReproduce()
        );

        String expected = emptyIfNull(
                data.expectedResult()
        );

        String actual = emptyIfNull(
                data.actualResult()
        );

        changeHistoryService.recordBugChange(
                bug, actor, "title",
                bug.getTitle(), title
        );

        changeHistoryService.recordBugChange(
                bug, actor, "description",
                bug.getDescription(), description
        );

        changeHistoryService.recordBugChange(
                bug, actor, "priority",
                bug.getPriority(), data.priority()
        );

        changeHistoryService.recordBugChange(
                bug, actor, "stepsToReproduce",
                bug.getStepsToReproduce(), steps
        );

        changeHistoryService.recordBugChange(
                bug, actor, "expectedResult",
                bug.getExpectedResult(), expected
        );

        changeHistoryService.recordBugChange(
                bug, actor, "actualResult",
                bug.getActualResult(), actual
        );

        bug.setTitle(title);
        bug.setDescription(description);
        bug.setPriority(data.priority());
        bug.setStepsToReproduce(steps);
        bug.setExpectedResult(expected);
        bug.setActualResult(actual);

        bugRepository.flush();

        return bug;
    }
    public BugResponse submitForFix(
            UserContext user,
            UUID bugId
    )   {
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
        requireStatus(bug, BugStatus.OPEN);

        return BugResponse.mapToResponse(
                changeStatus(
                        bug,
                        findUser(user.userId()),
                        BugStatus.PLANNED
                )
        );
    }
    public BugResponse startWork(
            UserContext user,
            UUID bugId
    )   {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        bug.getProject().getId(),
                        ProjectRole.DEVELOPER
                )
        );

        requireActiveProject(bug.getProject());
        requireStatus(bug, BugStatus.PLANNED);

        requireAssignedExecutor(bug, user);

        return BugResponse.mapToResponse(
                changeStatus(
                        bug,
                        findUser(user.userId()),
                        BugStatus.IN_PROGRESS
                )
        );
    }
    public BugResponse submitForVerification(
            UserContext user,
            UUID bugId
    )   {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        bug.getProject().getId(),
                        ProjectRole.DEVELOPER
                )
        );

        requireActiveProject(bug.getProject());
        requireStatus(bug, BugStatus.IN_PROGRESS);

        requireAssignedExecutor(bug, user);

        return BugResponse.mapToResponse(
                changeStatus(
                        bug,
                        findUser(user.userId()),
                        BugStatus.ON_VERIFICATION
                )
        );
    }
    public BugResponse setDeadline(
            UserContext user,
            UUID bugId,
            Instant deadline
    )   {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user,
                        bug.getProject().getId(),
                        ProjectRole.MANAGER
                )
        );

        requireActiveProject(bug.getProject());

        if (deadline != null
                && deadline.isBefore(bug.getCreatedAt())) {
            throw new IllegalArgumentException(
                    "Deadline cannot be before bug creation"
            );
        }

        User actor = findUser(user.userId());

        changeHistoryService.recordBugChange(
                bug,
                actor,
                "deadline",
                bug.getDeadline(),
                deadline
        );

        bug.setDeadline(deadline);

        bugRepository.flush();

        return BugResponse.mapToResponse(bug);
    }
    public void softDelete(
            UserContext user,
            UUID bugId
    )   {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        UUID projectId = bug.getProject().getId();

        requireActiveProject(bug.getProject());

        AccessDecision testerDecision =
                accessControlService.checkProjectRole(
                        user,
                        projectId,
                        ProjectRole.TESTER
                );

        AccessDecision managerDecision =
                accessControlService.checkProjectRole(
                        user,
                        projectId,
                        ProjectRole.MANAGER
                );

        boolean testerCanDelete =
                testerDecision.allowed()
                        && bug.getAuthor().getId().equals(user.userId())
                        && bug.getStatus() == BugStatus.OPEN;

        boolean managerCanDelete =
                managerDecision.allowed()
                        && !assignmentRepository.existsByBugIdAndStatus(
                        bugId,
                        AssignmentStatus.ACTIVE
                );

        if (!testerCanDelete && !managerCanDelete) {
            throw new AccessDeniedException(
                    "Bug deletion is not allowed"
            );
        }

        User actor = findUser(user.userId());

        Instant deletedAt = Instant.now();

        changeHistoryService.recordBugChange(
                bug,
                actor,
                "deletedAt",
                bug.getDeletedAt(),
                deletedAt
        );

        bug.setDeletedAt(deletedAt);
    }
    @Transactional(readOnly = true)
    public BugResponse getBug(
            UserContext user,
            UUID bugId
    )   {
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

        return BugResponse.mapToResponse(bug);
    }
    @Transactional(readOnly = true)
    public List<BugResponse> getBugs(
            UserContext user,
            UUID projectId,
            BugFilter filter
    )   {
        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        projectId
                )
        );

        if (filter != null && filter.query() != null && filter.query().length() > 255) {
            throw new IllegalArgumentException("Search query must not exceed 255 characters");
        }

        Specification<Bug> specification =
                (root, query, cb) -> {
                    root.fetch("author");

                    List<Predicate> predicates = new ArrayList<>();

                    predicates.add(
                            cb.equal(
                                    root.get("project").get("id"),
                                    projectId
                            )
                    );

                    predicates.add(
                            cb.isNull(root.get("deletedAt"))
                    );

                    if (filter != null) {

                        if (filter.status() != null) {
                            predicates.add(
                                    cb.equal(
                                            root.get("status"),
                                            filter.status()
                                    )
                            );
                        }

                        if (filter.priority() != null) {
                            predicates.add(
                                    cb.equal(
                                            root.get("priority"),
                                            filter.priority()
                                    )
                            );
                        }

                        if (filter.query() != null
                                && !filter.query().isBlank()) {

                            String search = "%"
                                    + escapeLike(
                                    filter.query()
                                            .trim()
                                            .toLowerCase(Locale.ROOT)
                            )
                                    + "%";

                            predicates.add(
                                    cb.or(
                                            cb.like(
                                                    cb.lower(root.get("title")),
                                                    search,
                                                    '\\'
                                            ),
                                            cb.like(
                                                    cb.lower(root.get("description")),
                                                    search,
                                                    '\\'
                                            )
                                    )
                            );
                        }

                        if (filter.assignedToMe()) {

                            Subquery<UUID> subquery =
                                    query.subquery(UUID.class);

                            Root<Assignment> assignment =
                                    subquery.from(Assignment.class);

                            subquery.select(
                                    assignment.get("id")
                            );

                            subquery.where(
                                    cb.equal(
                                            assignment.get("bug").get("id"),
                                            root.get("id")
                                    ),
                                    cb.equal(
                                            assignment.get("executor").get("id"),
                                            user.userId()
                                    ),
                                    cb.equal(
                                            assignment.get("status"),
                                            AssignmentStatus.ACTIVE
                                    )
                            );

                            predicates.add(cb.exists(subquery));
                        }
                    }

                    return cb.and(
                            predicates.toArray(new Predicate[0])
                    );
                };

        return bugRepository.findAll(specification)
                .stream()
                .map(BugResponse::mapToResponse)
                .toList();
    }
    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new EntityNotFoundException("User not found")
                );
    }

    private Project findProjectForUpdate(UUID projectId) {
        Project project = projectRepository
                .findByIdForUpdate(projectId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Project not found")
                );

        entityManager.refresh(
                project,
                LockModeType.PESSIMISTIC_WRITE
        );

        return project;
    }

    private Bug findBugForUpdate(UUID bugId) {
        Bug existing = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Bug not found")
                );

        findProjectForUpdate(existing.getProject().getId());

        Bug bug = bugRepository.findByIdForUpdate(bugId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Bug not found")
                );

        entityManager.refresh(
                bug,
                LockModeType.PESSIMISTIC_WRITE
        );

        if (bug.getDeletedAt() != null) {
            throw new EntityNotFoundException("Bug not found");
        }

        return bug;
    }
    private void requireAccess(AccessDecision decision)   {
        if (!decision.allowed()) {
            throw new AccessDeniedException(decision.reason());
        }
    }

    private void requireActiveProject(Project project) {
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is archived"
            );
        }
    }

    private void requireStatus(
            Bug bug,
            BugStatus expected
    ) {
        if (bug.getStatus() != expected) {
            throw new IllegalStateException(
                    "Expected bug status: " + expected
            );
        }
    }
    private void requireAssignedExecutor(
            Bug bug,
            UserContext user
    )   {
        Assignment assignment = assignmentRepository
                .findByBugIdAndStatus(
                        bug.getId(),
                        AssignmentStatus.ACTIVE
                )
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Bug has no active assignment"
                        )
                );

        if (!assignment.getExecutor()
                .getId()
                .equals(user.userId())) {

            throw new AccessDeniedException(
                    "User is not assigned to this bug"
            );
        }
    }
    private Bug changeStatus(
            Bug bug,
            User actor,
            BugStatus next
    ) {
        BugStatus oldStatus = bug.getStatus();

        bug.transitionTo(next);

        changeHistoryService.recordBugChange(
                bug,
                actor,
                "status",
                oldStatus,
                next
        );

        bugRepository.flush();

        return bug;
    }


    private void validateBugData(BugData data) {

        ValidationResult result =
                validationService.validateBugData(data);

        if (!result.valid()) {
            throw new IllegalArgumentException(result.reason());
        }
    }

    private String emptyIfNull(String value) {
        return value == null ? "" : value;
    }

    private String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
