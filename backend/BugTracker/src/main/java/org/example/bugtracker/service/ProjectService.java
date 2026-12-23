package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.MembershipData;
import org.example.bugtracker.DTOs.MembershipResponse;
import org.example.bugtracker.DTOs.ProjectData;
import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.ProjectMembership;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.MembershipStatus;
import org.example.bugtracker.entity.enums.ProjectRole;
import org.example.bugtracker.entity.enums.ProjectStatus;
import org.example.bugtracker.repository.ProjectMembershipRepository;
import org.example.bugtracker.repository.ProjectRepository;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.access.AccessDeniedException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ProjectService {
    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final UserRepository userRepository;
    private final AccessControlService accessControlService;
    private final EntityManager entityManager;

    public Project createProject(UserContext user, ProjectData data)   {
        accessControlService.lockUserForOperation(user);

        requireAccess(accessControlService.checkGlobalAdmin(user));

        Project project = new Project();

        applyProjectData(project, data);
        project.setStatus(ProjectStatus.ACTIVE);

        return projectRepository.save(project);
    }

    @Transactional(readOnly = true)
    public Project getProject(UserContext user, UUID projectId)   {
        Project project = findProject(projectId);
        requireAccess(
                accessControlService.checkProjectMember(
                        user, projectId
                )
        );

        return project;
    }

    @Transactional(readOnly = true)
    public List<MembershipResponse> listMembers(UserContext user, UUID projectId)   {
        findProject(projectId);
        requireAccess(accessControlService.checkProjectMember(user, projectId)
        );
        return projectMembershipRepository.findAllByProjectIdAndStatus(projectId, MembershipStatus.ACTIVE)
                .stream()
                .map(MembershipResponse::mapToResponse)
                .toList();
    }

    public Project updateProject(
            UserContext user,
            UUID projectId,
            ProjectData data
    )   {
        accessControlService.lockUserForOperation(user);

        Project project = findProjectForUpdate(projectId);

        requireAccess(
                accessControlService.checkProjectRole(
                        user, projectId, ProjectRole.MANAGER
                )
        );

        requireActiveProject(project);

        applyProjectData(project, data);

        return project;
    }

    public Project archiveProject(
            UserContext user,
            UUID projectId
    )   {
        accessControlService.lockUserForOperation(user);

        requireAccess(
                accessControlService.checkGlobalAdmin(user)
        );

        Project project = findProjectForUpdate(projectId);

        requireActiveProject(project);

        project.setStatus(ProjectStatus.ARCHIVED);
        project.setArchivedAt(Instant.now());

        return project;
    }

    public ProjectMembership manageMembership(
            UserContext user,
            UUID projectId,
            MembershipData data
    )   {
        if (data != null && data.status() == MembershipStatus.ACTIVE
                && data.role() != null && data.role() != ProjectRole.MANAGER && data.userId() != null) {
            findProject(projectId);
            requireManager(user, projectId);
            accessControlService.lockUsersForOperation(user, data.userId());
        } else {
            accessControlService.lockUserForOperation(user);
        }

        Project project = findProjectForUpdate(projectId);

        requireManager(user, projectId);

        requireActiveProject(project);

        if (data.role() == null || data.status() == null) {
            throw new IllegalArgumentException(
                    "Role and status are required"
            );
        }

        if (data.role() == ProjectRole.MANAGER) {
            throw new AccessDeniedException(
                    "Only global admin can appoint managers"
            );
        }

        User member = findUser(data.userId());

        ProjectMembership current = projectMembershipRepository
                .findByUserIdAndProjectIdAndStatus(
                        member.getId(),
                        projectId,
                        MembershipStatus.ACTIVE
                )
                .orElse(null);

        if (current != null
                && current.getRole() == ProjectRole.MANAGER) {
            throw new AccessDeniedException(
                    "Manager membership cannot be changed here"
            );
        }

        if (data.status() == MembershipStatus.INACTIVE) {

            if (current == null) {
                throw new IllegalStateException(
                        "Active membership not found"
                );
            }

            if (current.getRole() != data.role()) {
                throw new IllegalStateException(
                        "Membership role does not match"
                );
            }

            deactivateMembership(current);

            return current;
        }

        requireActiveUser(member);

        if (current != null) {

            if (current.getRole() == data.role()) {
                return current;
            }

            deactivateMembership(current);

            projectMembershipRepository.flush();
        }

        return createMembership(
                member, project, data.role()
        );
    }

    public ProjectMembership appointManager(
            UserContext user,
            UUID projectId,
            UUID userId
    )   {
        requireAccess(
                accessControlService.checkGlobalAdmin(user)
        );

        accessControlService.lockUsersForOperation(user, userId);
        requireAccess(accessControlService.checkGlobalAdmin(user));

        Project project = findProjectForUpdate(projectId);

        requireActiveProject(project);

        User manager = findUser(userId);

        requireActiveUser(manager);

        ProjectMembership currentManager = projectMembershipRepository
                .findByProjectIdAndRoleAndStatus(
                        projectId,
                        ProjectRole.MANAGER,
                        MembershipStatus.ACTIVE
                )
                .orElse(null);

        if (currentManager != null
                && currentManager.getUser().getId().equals(userId)) {
            return currentManager;
        }

        ProjectMembership currentMembership = projectMembershipRepository
                .findByUserIdAndProjectIdAndStatus(
                        userId,
                        projectId,
                        MembershipStatus.ACTIVE
                )
                .orElse(null);

        if (currentManager != null) {
            deactivateMembership(currentManager);
        }

        if (currentMembership != null) {
            deactivateMembership(currentMembership);
        }

        projectMembershipRepository.flush();

        return createMembership(
                manager, project, ProjectRole.MANAGER
        );
    }

    private Project findProjectForUpdate(UUID projectId){
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new EntityNotFoundException("Not found"));
        entityManager.refresh(project, LockModeType.PESSIMISTIC_WRITE);
        return project;
    }

    private Project findProject(UUID projectId){
        return projectRepository.findById(projectId).orElseThrow(()->new EntityNotFoundException("Not found"));
    }

    private ProjectMembership createMembership(User user, Project project, ProjectRole role){
        ProjectMembership membership = new ProjectMembership();
        membership.setUser(user);
        membership.setProject(project);
        membership.setRole(role);
        membership.setStatus(MembershipStatus.ACTIVE);
        return projectMembershipRepository.save(membership);
    }
    private void deactivateMembership(ProjectMembership membership){
        membership.setStatus(MembershipStatus.INACTIVE);
        membership.setLeftAt(Instant.now());
    }
    private void applyProjectData(Project project, ProjectData data){
        if(data.name()==null || data.name().isBlank()
        || data.description().isBlank() || data.description() == null){
            throw new IllegalArgumentException("reuired");
        }
        project.setName(data.name().trim());
        project.setDescription(data.description().trim());
        project.setRepositoryUrl(data.repositoryUrl() == null ||
                data.repositoryUrl().isBlank()?null : data.repositoryUrl().trim());
    }
    private void requireActiveUser(User user){
        if(!user.isActive() || user.isLocked()) throw new IllegalArgumentException("");
    }
    private void requireActiveProject(Project project){
        if(project.getStatus() != ProjectStatus.ACTIVE) throw new IllegalArgumentException("");
    }
    private void requireManager(UserContext user, UUID projectId) {
        requireAccess(accessControlService.checkProjectRole(user, projectId, ProjectRole.MANAGER));
    }
    private void requireAccess(AccessDecision decision)   {
        if(!decision.allowed()){
            throw new AccessDeniedException(decision.reason());
        }
    }
    private User findUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() ->
                        new EntityNotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public List<Project> getAllProjects(UserContext user) {
        requireAccess(
                accessControlService.checkGlobalAdmin(user)
        );

        return projectRepository.findAll(
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
    }

    @Transactional(readOnly = true)
    public MembershipResponse getCurrentMembership(
            UserContext user,
            UUID projectId
    ) {
        findProject(projectId);

        requireAccess(
                accessControlService.checkProjectMember(
                        user, projectId
                )
        );

        ProjectMembership membership = projectMembershipRepository
                .findByUserIdAndProjectIdAndStatus(
                        user.userId(),
                        projectId,
                        MembershipStatus.ACTIVE
                )
                .orElseThrow(() -> new AccessDeniedException(
                        "Active membership not found"
                ));

        return MembershipResponse.mapToResponse(membership);
    }

    @Transactional(readOnly = true)
    public List<Project> getProjects(UserContext user) {
        User currentUser = findUser(user.userId());

        if (!currentUser.isActive() || currentUser.isLocked()) {
            throw new AccessDeniedException(
                    "User account is inactive or locked"
            );
        }

        return projectRepository.findAllByUserMembership(
                currentUser.getId(),
                MembershipStatus.ACTIVE
        );
    }
}
