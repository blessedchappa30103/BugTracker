package org.example.bugtracker;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.example.bugtracker.DTOs.LoginRequest;
import org.example.bugtracker.DTOs.MembershipData;
import org.example.bugtracker.entity.Bug;
import org.example.bugtracker.entity.Project;
import org.example.bugtracker.entity.ProjectMembership;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.*;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.CustomUserDetails;
import org.example.bugtracker.security.UserContext;
import org.example.bugtracker.service.AssignmentService;
import org.example.bugtracker.service.AuthService;
import org.example.bugtracker.service.BugContentService;
import org.example.bugtracker.service.BugService;
import org.example.bugtracker.service.FileStorageService;
import org.example.bugtracker.service.ProjectService;
import org.example.bugtracker.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class UserAccountConcurrencyIntegrationTests {
    private static final String OLD_PASSWORD = "Initial test password";
    private static final String NEW_PASSWORD = "Changed test password";
    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(10);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transactions;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private ProjectRepository projects;
    @Autowired private ProjectMembershipRepository memberships;
    @Autowired private BugRepository bugs;
    @Autowired private AssignmentRepository assignments;
    @Autowired private ChangeHistoryRepository history;
    @Autowired private UserService userService;
    @Autowired private AuthService authService;
    @Autowired private BugService bugService;
    @Autowired private AssignmentService assignmentService;
    @Autowired private ProjectService projectService;
    @Autowired private BugContentService bugContentService;
    @Autowired private FileStorageService fileStorageService;

    private final List<UUID> userIds = new ArrayList<>();
    private final ExecutorService workers = Executors.newFixedThreadPool(2);
    private User admin;
    private User tester;
    private Project project;
    private Bug bug;

    @BeforeEach
    void setUp() {
        admin = createUser(SystemRole.GLOBAL_ADMIN);
        tester = createUser(SystemRole.USER);
        Project newProject = new Project();
        newProject.setName("Account concurrency");
        newProject.setDescription("Project for account concurrency tests");
        project = projects.save(newProject);
        addMember(tester, ProjectRole.TESTER);

        Bug newBug = new Bug();
        newBug.setProject(project);
        newBug.setAuthor(tester);
        newBug.setTitle("Concurrency");
        newBug.setDescription("Bug for account concurrency tests");
        newBug.setPriority(BugPriority.HIGH);
        bug = bugs.save(newBug);
    }

    @AfterEach
    void cleanUp() throws InterruptedException {
        workers.shutdownNow();
        assertThat(workers.awaitTermination(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        SecurityContextHolder.clearContext();
        if (bug != null) {
            jdbc.update("DELETE FROM change_history WHERE bug_id = ?", bug.getId());
            jdbc.update("DELETE FROM assignments WHERE bug_id = ?", bug.getId());
            jdbc.update("DELETE FROM attachments WHERE bug_id = ?", bug.getId());
            bugs.deleteById(bug.getId());
        }
        if (project != null) {
            jdbc.update("DELETE FROM project_membership WHERE project_id = ?", project.getId());
            projects.deleteById(project.getId());
        }
        users.deleteAllById(userIds);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void businessRequestWaitsForAccountChangeAndDeniesWithFreshState(boolean lockAccount) throws Exception {
        CountDownLatch accountChanged = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> administrator = workers.submit(() -> transactions.executeWithoutResult(status -> {
            if (lockAccount) {
                userService.setAccountLocked(context(admin), tester.getId(), true);
            } else {
                userService.setActive(context(admin), tester.getId(), false);
            }
            entityManager.flush();
            accountChanged.countDown();
            await(commit);
        }));

        Future<?> request;
        try {
            await(accountChanged);
            CompletableFuture<Integer> requestPid = new CompletableFuture<>();
            request = workers.submit(() -> transactions.executeWithoutResult(status -> {
                User loaded = users.findById(tester.getId()).orElseThrow();
                assertThat(loaded.isActive()).isTrue();
                assertThat(loaded.isLocked()).isFalse();
                requestPid.complete(backendPid());
                try {
                    mvc.perform(post("/api/bugs/{id}/submit-for-fix", bug.getId())
                                    .with(user(new CustomUserDetails(loaded))).with(csrf()))
                            .andExpect(status().isForbidden())
                            .andExpect(jsonPath("$.message").value(lockAccount ? "User is locked" : "User is inactive"));
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                status.setRollbackOnly();
            }));
            assertWaitingForUserLock(requestPid, "for share");
        } finally {
            commit.countDown();
        }

        get(administrator);
        get(request);
        assertBugUnchanged();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void accountChangeWaitsForBusinessCommit(boolean lockAccount) throws Exception {
        CountDownLatch bugChanged = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> business = workers.submit(() -> transactions.executeWithoutResult(status -> {
            bugService.submitForFix(context(tester), bug.getId());
            bugChanged.countDown();
            await(commit);
        }));

        Future<?> administrator;
        try {
            await(bugChanged);
            CompletableFuture<Integer> adminPid = new CompletableFuture<>();
            administrator = workers.submit(() -> transactions.executeWithoutResult(status -> {
                adminPid.complete(backendPid());
                if (lockAccount) {
                    userService.setAccountLocked(context(admin), tester.getId(), true);
                } else {
                    userService.setActive(context(admin), tester.getId(), false);
                }
            }));
            assertWaitingForUserLock(adminPid, "for no key update");
        } finally {
            commit.countDown();
        }

        get(business);
        get(administrator);
        User saved = users.findById(tester.getId()).orElseThrow();
        assertThat(saved.isLocked()).isEqualTo(lockAccount);
        assertThat(saved.isActive()).isEqualTo(lockAccount);
        assertThat(bugs.findById(bug.getId()).orElseThrow().getStatus()).isEqualTo(BugStatus.PLANNED);
        assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).hasSize(1);
    }

    @Test
    void checksManagerBeforeWaitingAndRejectsUnavailableExecutorAfterWaiting() throws Exception {
        User manager = createUser(SystemRole.USER);
        User developer = createUser(SystemRole.USER);
        addMember(manager, ProjectRole.MANAGER);
        addMember(developer, ProjectRole.DEVELOPER);
        bug.setStatus(BugStatus.PLANNED);
        bugs.save(bug);

        CountDownLatch developerDisabled = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> administrator = workers.submit(() -> transactions.executeWithoutResult(status -> {
            userService.setActive(context(admin), developer.getId(), false);
            entityManager.flush();
            developerDisabled.countDown();
            await(commit);
        }));

        Future<?> assignment;
        try {
            await(developerDisabled);
            Future<?> unauthorized = workers.submit(() -> assignmentService.assignExecutor(
                    context(tester), bug.getId(), developer.getId()
            ));
            assertThatThrownBy(() -> unauthorized.get(3, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(AccessDeniedException.class)
                    .hasRootCauseMessage("Insufficient project role");

            CompletableFuture<Integer> assignmentPid = new CompletableFuture<>();
            assignment = workers.submit(() -> transactions.executeWithoutResult(status -> {
                assignmentPid.complete(backendPid());
                assignmentService.assignExecutor(context(manager), bug.getId(), developer.getId());
            }));
            assertWaitingForUserLock(assignmentPid, "for share");
        } finally {
            commit.countDown();
        }

        get(administrator);
        assertThatThrownBy(() -> get(assignment))
                .hasCauseInstanceOf(AccessDeniedException.class)
                .hasRootCauseMessage("User is inactive");
        assertThat(assignments.findAllByBugIdOrderByAssignedAtDesc(bug.getId())).isEmpty();
        assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechecksMembershipTargetAfterWaiting(boolean appointManager) throws Exception {
        User manager = createUser(SystemRole.USER);
        User candidate = createUser(SystemRole.USER);
        addMember(manager, ProjectRole.MANAGER);
        CountDownLatch candidateLocked = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> administrator = workers.submit(() -> transactions.executeWithoutResult(status -> {
            userService.setAccountLocked(context(admin), candidate.getId(), true);
            entityManager.flush();
            candidateLocked.countDown();
            await(commit);
        }));

        Future<?> request;
        try {
            await(candidateLocked);
            CompletableFuture<Integer> requestPid = new CompletableFuture<>();
            request = workers.submit(() -> transactions.executeWithoutResult(status -> {
                requestPid.complete(backendPid());
                if (appointManager) {
                    projectService.appointManager(context(admin), project.getId(), candidate.getId());
                } else {
                    projectService.manageMembership(context(manager), project.getId(), new MembershipData(
                            candidate.getId(), ProjectRole.DEVELOPER, MembershipStatus.ACTIVE
                    ));
                }
            }));
            assertWaitingForUserLock(requestPid, "for share");
        } finally {
            commit.countDown();
        }

        get(administrator);
        assertThatThrownBy(() -> get(request)).hasCauseInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_membership WHERE project_id = ?",
                Integer.class, project.getId())).isEqualTo(2);
        assertThat(memberships.findByProjectIdAndRoleAndStatus(
                project.getId(), ProjectRole.MANAGER, MembershipStatus.ACTIVE
        ).orElseThrow().getUser().getId()).isEqualTo(manager.getId());
    }

    @Test
    void loginRejectsOldPasswordAfterConcurrentPasswordChange() throws Exception {
        tester.setCredential(passwordEncoder.encode(OLD_PASSWORD));
        tester = users.save(tester);
        CountDownLatch passwordChanged = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> change = workers.submit(() -> transactions.executeWithoutResult(status -> {
            authService.changePassword(context(tester), OLD_PASSWORD, NEW_PASSWORD);
            entityManager.flush();
            passwordChanged.countDown();
            await(commit);
        }));

        MockHttpServletRequest request = new MockHttpServletRequest();
        Future<?> login;
        try {
            await(passwordChanged);
            CompletableFuture<Integer> loginPid = new CompletableFuture<>();
            login = workers.submit(() -> transactions.executeWithoutResult(status -> {
                loginPid.complete(backendPid());
                authService.login(new LoginRequest(tester.getEmail(), OLD_PASSWORD), request, new MockHttpServletResponse());
            }));
            assertWaitingForUserLock(loginPid, "for no key update");
        } finally {
            commit.countDown();
        }

        get(change);
        assertThatThrownBy(() -> get(login)).hasCauseInstanceOf(BadCredentialsException.class);
        assertThat(request.getSession(false)).isNull();
        assertThat(users.findById(tester.getId()).orElseThrow().getLastLoginAt()).isNull();

        authService.login(new LoginRequest(tester.getEmail(), NEW_PASSWORD), request, new MockHttpServletResponse());
        assertThat(request.getSession(false)).isNotNull();
        assertThat(users.findById(tester.getId()).orElseThrow().getLastLoginAt()).isNotNull();
    }

    @Test
    void crossedAdministratorActionsFinishInOneOrder() throws Exception {
        User otherAdmin = createUser(SystemRole.GLOBAL_ADMIN);
        CountDownLatch ready = new CountDownLatch(2);
        Future<Boolean> first = workers.submit(() -> lockOtherAdmin(ready, admin, otherAdmin));
        Future<Boolean> second = workers.submit(() -> lockOtherAdmin(ready, otherAdmin, admin));

        assertThat(List.of(get(first), get(second))).containsExactlyInAnyOrder(true, false);
        assertThat(users.findById(admin.getId()).orElseThrow().isLocked())
                .isNotEqualTo(users.findById(otherAdmin.getId()).orElseThrow().isLocked());
    }

    @Test
    void rollbackDiscardsFlushedBugAndHistory() {
        transactions.executeWithoutResult(status -> {
            bugService.submitForFix(context(tester), bug.getId());
            assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).hasSize(1);
            status.setRollbackOnly();
        });

        assertBugUnchanged();
    }

    @Test
    void rollbackRemovesAttachmentAndFile() {
        UUID fileRef = transactions.execute(status -> {
            MockMultipartFile file = new MockMultipartFile(
                    "file", "attachment.txt", "text/plain", new byte[]{'a'}
            );
            UUID ref = bugContentService.addAttachment(context(tester), bug.getId(), file).getFileRef();
            assertThat(fileStorageService.retrieveFile(ref).exists()).isTrue();
            status.setRollbackOnly();
            return ref;
        });

        assertThatThrownBy(() -> fileStorageService.retrieveFile(fileRef))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("File not found");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM attachments WHERE bug_id = ?", Long.class, bug.getId()
        )).isZero();
        assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).isEmpty();
    }

    private boolean lockOtherAdmin(CountDownLatch ready, User actor, User target) {
        ready.countDown();
        await(ready);
        try {
            userService.setAccountLocked(context(actor), target.getId(), true);
            return true;
        } catch (AccessDeniedException e) {
            assertThat(e).hasMessage("User is locked");
            return false;
        }
    }

    private User createUser(SystemRole role) {
        User user = new User();
        user.setFullName(role.name());
        user.setSystemRole(role);
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setCredential("Unused");
        User saved = users.save(user);
        userIds.add(saved.getId());
        return saved;
    }

    private void addMember(User user, ProjectRole role) {
        ProjectMembership membership = new ProjectMembership();
        membership.setProject(project);
        membership.setUser(user);
        membership.setRole(role);
        memberships.save(membership);
    }

    private void assertBugUnchanged() {
        assertThat(bugs.findById(bug.getId()).orElseThrow().getStatus()).isEqualTo(BugStatus.OPEN);
        assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).isEmpty();
    }

    private static UserContext context(User user) {
        return new UserContext(user.getId());
    }

    private int backendPid() {
        return jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private void assertWaitingForUserLock(CompletableFuture<Integer> pid, String lockSql) throws Exception {
        int connection = get(pid);
        long until = System.nanoTime() + WAIT_TIMEOUT.toNanos();
        while (System.nanoTime() < until) {
            List<String> waiting = jdbc.queryForList("""
                    SELECT query
                    FROM pg_stat_activity
                    WHERE pid = ? AND wait_event_type = 'Lock'
                      AND cardinality(pg_blocking_pids(pid)) > 0
                    """, String.class, connection);
            if (!waiting.isEmpty()) {
                assertThat(waiting.getFirst()).containsIgnoringCase(" from users ").containsIgnoringCase(lockSql);
                return;
            }
            Thread.sleep(20);
        }
        fail("Expected PostgreSQL backend %s to wait for %s on users", connection, lockSql);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static <T> T get(Future<T> future) throws Exception {
        return future.get(WAIT_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }
}
