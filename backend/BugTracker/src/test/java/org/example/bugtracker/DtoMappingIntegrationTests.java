package org.example.bugtracker;

import org.example.bugtracker.entity.*;
import org.example.bugtracker.entity.enums.*;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.CustomUserDetails;
import org.example.bugtracker.service.FileStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DtoMappingIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ProjectRepository projects;
    @Autowired private ProjectMembershipRepository memberships;
    @Autowired private BugRepository bugs;
    @Autowired private AssignmentRepository assignments;
    @Autowired private ChangeHistoryRepository history;
    @Autowired private ReleaseRepository releases;
    @Autowired private CommitReferenceRepository references;
    @Autowired private FileStorageService fileStorage;
    @Value("${app.storage.path}") private Path storagePath;

    private User author;
    private User executor;
    private User manager;
    private Project project;
    private Bug bug;
    private final List<UUID> createdBugs = new ArrayList<>();

    @BeforeEach
    void setUp() {
        author = createUser("Bug author");
        executor = createUser("Bug executor");
        manager = createUser("Project manager");

        Project newProject = new Project();
        newProject.setName("DTO mapping");
        newProject.setDescription("Project for DTO mapping tests");
        project = projects.save(newProject);

        addMember(author, ProjectRole.TESTER);
        addMember(executor, ProjectRole.DEVELOPER);
        addMember(manager, ProjectRole.MANAGER);

        Bug newBug = new Bug();
        newBug.setProject(project);
        newBug.setAuthor(author);
        newBug.setTitle("Bug DTO");
        newBug.setDescription("Bug by another member");
        newBug.setPriority(BugPriority.HIGH);
        bug = bugs.save(newBug);
    }

    @AfterEach
    void cleanUp() {
        if (bug != null) createdBugs.add(bug.getId());
        for (UUID bugId : createdBugs) {
            jdbc.queryForList("DELETE FROM attachments WHERE bug_id = ? RETURNING file_ref", UUID.class, bugId)
                    .forEach(fileStorage::removeFile);
            jdbc.update("DELETE FROM change_history WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM comments WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM verifications WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM assignments WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM bug_fix_release WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM commit_references WHERE bug_id = ?", bugId);
            jdbc.update("DELETE FROM bugs WHERE id = ?", bugId);
        }
        if (project != null) {
            jdbc.update("""
                    DELETE FROM change_history WHERE release_id IN (SELECT id FROM releases WHERE project_id = ?)
                    """, project.getId());
            jdbc.update("DELETE FROM releases WHERE project_id = ?", project.getId());
            jdbc.update("DELETE FROM project_membership WHERE project_id = ?", project.getId());
            projects.deleteById(project.getId());
        }
        for (User member : new User[]{author, executor, manager}) {
            if (member != null) {
                users.deleteById(member.getId());
            }
        }
    }

    @Test
    void readsBugsMembersAndHistoryWithOtherUsers() throws Exception {
        history.save(new ChangeHistory("title", "Old", bug.getTitle(), author, bug, null));
        history.save(new ChangeHistory("status", null, "OPEN", manager, bug, null));

        mvc.perform(get("/api/bugs/{id}", bug.getId()).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorFullName").value(author.getFullName()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        mvc.perform(get("/api/projects/{id}/bugs", project.getId())
                        .param("query", "Bug DTO").with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].authorFullName").value(author.getFullName()));
        mvc.perform(get("/api/projects/{id}/members", project.getId())
                        .with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.userFullName == 'Project manager')]").isNotEmpty());
        mvc.perform(get("/api/bugs/{id}/history", bug.getId()).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.changedByFullName == 'Bug author')]").isNotEmpty());
    }

    @Test
    void listsOnlyCurrentMembershipsAndPreservesRoleHistory() throws Exception {
        String path = "/api/projects/" + project.getId() + "/members";
        setMembership(path, ProjectRole.TESTER, MembershipStatus.ACTIVE);
        String developer = setMembership(path, ProjectRole.DEVELOPER, MembershipStatus.ACTIVE);
        assertThat(setMembership(path, ProjectRole.DEVELOPER, MembershipStatus.ACTIVE)).isEqualTo(developer);

        mvc.perform(get(path).with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.status == 'INACTIVE')]").isEmpty())
                .andExpect(jsonPath("$[?(@.id == '%s')].role".formatted(developer)).value("DEVELOPER"));

        setMembership(path, ProjectRole.DEVELOPER, MembershipStatus.INACTIVE);
        mvc.perform(get(path).with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(path).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isForbidden());

        String rejoined = setMembership(path, ProjectRole.TESTER, MembershipStatus.ACTIVE);
        assertThat(rejoined).isNotEqualTo(developer);
        assertThat(jdbc.queryForList("""
                SELECT role FROM project_membership
                WHERE project_id = ? AND user_id = ? AND status = 'INACTIVE' AND left_at IS NOT NULL
                ORDER BY joined_at
                """, String.class, project.getId(), executor.getId()))
                .containsExactly("DEVELOPER", "TESTER", "DEVELOPER");

        manager.setSystemRole(SystemRole.GLOBAL_ADMIN);
        manager = users.save(manager);
        mvc.perform(put("/api/projects/{id}/manager/{userId}", project.getId(), executor.getId())
                        .with(user(new CustomUserDetails(manager))).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));
        mvc.perform(get(path).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.role == 'MANAGER')].userId").value(executor.getId().toString()));
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM project_membership
                WHERE project_id = ? AND status = 'INACTIVE' AND left_at IS NOT NULL
                """, Integer.class, project.getId())).isEqualTo(5);
    }

    private String setMembership(String path, ProjectRole role, MembershipStatus status) throws Exception {
        String response = mvc.perform(put(path).with(user(new CustomUserDetails(manager))).with(csrf())
                        .contentType("application/json").content("""
                                {"userId":"%s","role":"%s","status":"%s"}
                                """.formatted(executor.getId(), role, status)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").stringValue();
    }

    @Test
    void attachmentValidationRejectsInvalidFilesWithoutWritingAndPreservesAuthorizedDownloads() throws Exception {
        String upload = "/api/bugs/" + bug.getId() + "/attachments";
        byte[] text = "UTF-8 QA report: Привет\n".getBytes(StandardCharsets.UTF_8);
        Set<Path> filesBefore = storedFiles();
        for (String name : new String[]{"report.exe", "renamed.png", "report"}) {
            mvc.perform(multipart(upload).file(new MockMultipartFile("file", name, "image/png", text))
                            .with(user(new CustomUserDetails(author))).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        assertThat(storedFiles()).isEqualTo(filesBefore);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM attachments WHERE bug_id = ?", Long.class, bug.getId()))
                .isZero();
        assertThat(history.findAllByBugIdOrderByChangedAtDesc(bug.getId())).isEmpty();

        String response = mvc.perform(multipart(upload)
                        .file(new MockMultipartFile("file", "report.TXT", "image/png", text))
                        .with(user(new CustomUserDetails(author))).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("text/plain"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).get("id").stringValue());
        String download = "/api/attachments/" + id + "/download";
        mvc.perform(get(download).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", containsString("attachment;")))
                .andExpect(content().bytes(text));

        setMembership("/api/projects/" + project.getId() + "/members", ProjectRole.DEVELOPER, MembershipStatus.INACTIVE);
        mvc.perform(get(download).with(user(new CustomUserDetails(executor))))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(upload).file(new MockMultipartFile("file", "report.txt", "text/plain", text))
                        .with(user(new CustomUserDetails(executor))).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM attachments WHERE bug_id = ?", Long.class, bug.getId()))
                .isEqualTo(1);
        assertThat(storedFiles()).hasSize(filesBefore.size() + 1);
    }

    private Set<Path> storedFiles() throws Exception {
        try (var files = Files.list(storagePath)) {
            return files.collect(Collectors.toSet());
        }
    }

    @ParameterizedTest
    @CsvSource({"description,10000", "stepsToReproduce,10000", "expectedResult,5000", "actualResult,5000"})
    void enforcesBugTextLimitsOnCreateAndUpdate(String field, int maximum) throws Exception {
        String create = "/api/projects/" + project.getId() + "/bugs";
        String update = "/api/bugs/" + bug.getId();
        Map<String, String> data = new HashMap<>(Map.of("title", bug.getTitle(), "description", "QA", "priority", "HIGH"));
        for (String value : List.of("x", "Ж", "😀", textAt(maximum - 1), textAt(maximum))) {
            data.put(field, value);
            createdBugs.add(createdId(json(post(create), author, data).andExpect(jsonPath("$." + field).value(value))));
            json(put(update), author, data).andExpect(status().isOk()).andExpect(jsonPath("$." + field).value(value));
        }
        data.put(field, textAt(maximum + 1));
        expectLimitError(json(post(create), author, data), field, maximum);
        expectLimitError(json(put(update), author, data), field, maximum);
        mvc.perform(get(update).with(user(new CustomUserDetails(author))))
                .andExpect(jsonPath("$." + field).value(textAt(maximum)));

        for (String blank : List.of("", "   ")) {
            data.put(field, blank);
            if (field.equals("description")) {
                json(post(create), author, data).andExpect(status().isBadRequest());
                json(put(update), author, data).andExpect(status().isBadRequest());
            } else {
                createdBugs.add(createdId(json(post(create), author, data)));
                json(put(update), author, data).andExpect(status().isOk()).andExpect(jsonPath("$." + field).value(blank));
            }
        }
    }

    @Test
    void enforcesCommentAndReleaseLimitsOnCreateAndUpdate() throws Exception {
        String comments = "/api/bugs/" + bug.getId() + "/comments";
        String projectReleases = "/api/projects/" + project.getId() + "/releases";
        UUID comment = createdId(json(post(comments), author, Map.of("content", "x")));
        UUID release = createdId(json(post(projectReleases), manager, releaseData("initial", "Ж")));
        for (String value : List.of("x", "Ж", "😀", textAt(4999), textAt(5000))) {
            json(post(comments), author, Map.of("content", value)).andExpect(status().isCreated());
            json(put("/api/comments/{id}", comment), author, Map.of("content", value))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content").value(value));
            json(post(projectReleases), manager, releaseData(UUID.randomUUID().toString(), value))
                    .andExpect(status().isCreated());
            json(put("/api/releases/{id}", release), manager, releaseData("initial", value))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.description").value(value));
        }
        expectLimitError(json(post(comments), author, Map.of("content", textAt(5001))), "content", 5000);
        expectLimitError(json(put("/api/comments/{id}", comment), author, Map.of("content", textAt(5001))), "content", 5000);
        expectLimitError(json(post(projectReleases), manager, releaseData("rejected", textAt(5001))), "description", 5000);
        expectLimitError(json(put("/api/releases/{id}", release), manager, releaseData("initial", textAt(5001))), "description", 5000);
        for (String blank : List.of("", "   ")) {
            json(post(comments), author, Map.of("content", blank)).andExpect(status().isBadRequest());
            json(put("/api/comments/{id}", comment), author, Map.of("content", blank)).andExpect(status().isBadRequest());
            json(post(projectReleases), manager, releaseData("rejected", blank)).andExpect(status().isBadRequest());
            json(put("/api/releases/{id}", release), manager, releaseData("initial", blank)).andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT content FROM comments WHERE id = ?", String.class, comment))
                .isEqualTo(textAt(5000));
        assertThat(jdbc.queryForObject("SELECT description FROM releases WHERE id = ?", String.class, release))
                .isEqualTo(textAt(5000));
    }

    @Test
    void validatesVerificationCommentsAndSearchBeforeChangingState() throws Exception {
        bug.setStatus(BugStatus.ON_VERIFICATION);
        bugs.save(bug);
        assign(manager);
        String path = "/api/bugs/" + bug.getId();
        expectLimitError(json(post(path + "/verifications"), author,
                Map.of("result", "NOT_FIXED", "comment", textAt(5001))), "comment", 5000);
        assertThat(bugs.findById(bug.getId()).orElseThrow().getStatus()).isEqualTo(BugStatus.ON_VERIFICATION);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM verifications WHERE bug_id = ?", Long.class, bug.getId()))
                .isZero();
        for (String value : List.of("", "   ", "x", "Ж", "😀", textAt(4999), textAt(5000))) {
            json(post(path + "/verifications"), author, Map.of("result", "NOT_FIXED", "comment", value))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
            mvc.perform(post(path + "/submit-for-verification").with(user(new CustomUserDetails(executor))).with(csrf()))
                    .andExpect(status().isOk());
        }
        String search = "/api/projects/" + project.getId() + "/bugs";
        for (String query : List.of("", "   ", "x", "Ж", "😀", textAt(254), textAt(255))) {
            mvc.perform(get(search).param("query", query).with(user(new CustomUserDetails(author))))
                    .andExpect(status().isOk());
        }
        expectLimitError(mvc.perform(get(search).param("query", textAt(256)).with(user(new CustomUserDetails(author)))),
                "query", 255);
    }

    @Test
    void readsAndShortensLegacyTextWithoutLosingTheOriginalInHistory() throws Exception {
        String oldDescription = textAt(10001);
        String oldComment = textAt(5001);
        String path = "/api/bugs/" + bug.getId();
        UUID comment = createdId(json(post(path + "/comments"), author, Map.of("content", "Short")));
        UUID release = createdId(json(post("/api/projects/{id}/releases", project.getId()), manager, releaseData("1", "Short")));
        jdbc.update("UPDATE bugs SET description = ? WHERE id = ?", oldDescription, bug.getId());
        jdbc.update("UPDATE comments SET content = ? WHERE id = ?", oldComment, comment);
        jdbc.update("UPDATE releases SET description = ? WHERE id = ?", oldComment, release);
        mvc.perform(get(path).with(user(new CustomUserDetails(author))))
                .andExpect(jsonPath("$.description").value(oldDescription));
        mvc.perform(get(path + "/comments").with(user(new CustomUserDetails(author))))
                .andExpect(jsonPath("$[0].content").value(oldComment));
        mvc.perform(get("/api/releases/{id}", release).with(user(new CustomUserDetails(manager))))
                .andExpect(jsonPath("$.release.description").value(oldComment));
        json(put(path), author, Map.of("title", bug.getTitle(), "description", "Short", "priority", "HIGH"))
                .andExpect(status().isOk());
        json(put("/api/comments/{id}", comment), author, Map.of("content", "Short")).andExpect(status().isOk());
        json(put("/api/releases/{id}", release), manager, releaseData("1", "Short")).andExpect(status().isOk());
        assertThat(jdbc.queryForList("SELECT old_value FROM change_history WHERE bug_id = ?", String.class, bug.getId()))
                .contains(oldDescription, oldComment);
        assertThat(jdbc.queryForList("SELECT old_value FROM change_history WHERE release_id = ?", String.class, release))
                .contains(oldComment);
    }

    private ResultActions json(MockHttpServletRequestBuilder request, User actor, Map<String, String> body) throws Exception {
        return mvc.perform(request.with(user(new CustomUserDetails(actor))).with(csrf())
                .contentType("application/json").content(objectMapper.writeValueAsBytes(body)));
    }

    private UUID createdId(ResultActions result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").stringValue());
    }

    private void expectLimitError(ResultActions result, String field, int maximum) throws Exception {
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString(field)))
                .andExpect(jsonPath("$.message", containsString(Integer.toString(maximum))));
    }

    private Map<String, String> releaseData(String version, String description) {
        return Map.of("name", "QA release", "version", version, "description", description);
    }

    private String textAt(int length) {
        return "Тa😀" + "x".repeat(length - 4);
    }

    @Test
    void changesBugAndReturnsFreshUpdateTimeAndAuthor() throws Exception {
        bug.setStatus(BugStatus.PLANNED);
        bug = bugs.save(bug);
        assign(manager);
        Instant previousUpdatedAt = bugs.findById(bug.getId()).orElseThrow().getUpdatedAt();

        mvc.perform(get("/api/projects/{id}/bugs", project.getId())
                        .param("assignedToMe", "true").with(user(new CustomUserDetails(executor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].authorFullName").value(author.getFullName()));

        String response = mvc.perform(post("/api/bugs/{id}/start-work", bug.getId())
                        .with(user(new CustomUserDetails(executor))).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.authorFullName").value(author.getFullName()))
                .andReturn().getResponse().getContentAsString();
        Instant responseUpdatedAt = Instant.parse(objectMapper.readTree(response).get("updatedAt").stringValue());
        Bug saved = bugs.findById(bug.getId()).orElseThrow();
        assertThat(responseUpdatedAt).isAfter(previousUpdatedAt);
        assertThat(responseUpdatedAt).isCloseTo(saved.getUpdatedAt(), within(1, ChronoUnit.MICROS));

        mvc.perform(post("/api/bugs/{id}/submit-for-verification", bug.getId())
                        .with(user(new CustomUserDetails(executor))).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_VERIFICATION"));
        mvc.perform(post("/api/bugs/{id}/verifications", bug.getId())
                        .with(user(new CustomUserDetails(author))).with(csrf())
                        .contentType("application/json").content("""
                                {"result":"FIXED","comment":"Verified"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void cancelsAssignmentCreatedByAnotherManager() throws Exception {
        bug.setStatus(BugStatus.PLANNED);
        bug = bugs.save(bug);
        assign(author);

        mvc.perform(post("/api/bugs/{id}/assignments/cancel", bug.getId())
                        .with(user(new CustomUserDetails(manager))).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executorFullName").value(executor.getFullName()))
                .andExpect(jsonPath("$.assignedByFullName").value(author.getFullName()))
                .andExpect(jsonPath("$.assignedAt").isNotEmpty())
                .andExpect(jsonPath("$.endedAt").isNotEmpty())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/bugs/{id}/assignments/current", bug.getId())
                        .with(user(new CustomUserDetails(manager))))
                .andExpect(status().isNoContent());
    }

    @Test
    void assignsReleaseAndPreservesNestedReleaseResponse() throws Exception {
        bug.setStatus(BugStatus.CLOSED);
        bug = bugs.save(bug);

        Release release = new Release();
        release.setProject(project);
        release.setName("DTO release");
        release.setVersion("1.0");
        release.setDescription("Planned release");
        release.setStatus(ReleaseStatus.PLANNED);
        release = releases.save(release);

        mvc.perform(put("/api/bugs/{bugId}/planned-release/{releaseId}", bug.getId(), release.getId())
                        .with(user(new CustomUserDetails(manager))).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorFullName").value(author.getFullName()))
                .andExpect(jsonPath("$.plannedReleaseId").value(release.getId().toString()));
        mvc.perform(post("/api/releases/{releaseId}/bugs/{bugId}", release.getId(), bug.getId())
                        .with(user(new CustomUserDetails(manager))).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bugId").value(bug.getId().toString()));
        mvc.perform(get("/api/releases/{id}", release.getId()).with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.release.id").value(release.getId().toString()))
                .andExpect(jsonPath("$.links[0].bugId").value(bug.getId().toString()))
                .andExpect(jsonPath("$.links[0].status").value("PLANNED"));
    }

    @Test
    void updatesReferenceWithAnotherCreator() throws Exception {
        bug.setStatus(BugStatus.IN_PROGRESS);
        bug = bugs.save(bug);
        assign(manager);

        CommitReference reference = new CommitReference();
        reference.setBug(bug);
        reference.setCreator(author);
        reference.setType(CommitReferenceType.COMMIT);
        reference.setUrl("https://example.test/old-commit");
        reference = references.save(reference);

        mvc.perform(put("/api/references/{id}", reference.getId())
                        .with(user(new CustomUserDetails(executor))).with(csrf())
                        .contentType("application/json").content("""
                                {"type":"COMMIT","url":"https://example.test/new-commit"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creatorFullName").value(author.getFullName()))
                .andExpect(jsonPath("$.url").value("https://example.test/new-commit"))
                .andExpect(jsonPath("$.addedAt").isNotEmpty());
    }

    private User createUser(String name) {
        User member = new User();
        member.setFullName(name);
        member.setEmail(UUID.randomUUID() + "@example.test");
        member.setCredential("Unused");
        return users.save(member);
    }

    private void addMember(User member, ProjectRole role) {
        ProjectMembership membership = new ProjectMembership();
        membership.setUser(member);
        membership.setProject(project);
        membership.setRole(role);
        memberships.save(membership);
    }

    private void assign(User assignedBy) {
        Assignment assignment = new Assignment();
        assignment.setBug(bug);
        assignment.setExecutor(executor);
        assignment.setAssignedBy(assignedBy);
        assignments.save(assignment);
    }
}
