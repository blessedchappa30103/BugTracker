package org.example.bugtracker;

import org.example.bugtracker.entity.User;
import org.example.bugtracker.entity.enums.SystemRole;
import org.example.bugtracker.repository.UserRepository;
import org.example.bugtracker.security.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FullNameIntegrationTests {
    private static final String PASSWORD = "Local test password";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;

    private final Set<String> emails = new HashSet<>();
    private User administrator;

    @BeforeEach
    void setUp() {
        administrator = seed("Test Administrator", SystemRole.GLOBAL_ADMIN, "Unused");
    }

    @AfterEach
    void cleanUp() {
        emails.forEach(email -> users.findByEmail(email).ifPresent(users::delete));
    }

    @ParameterizedTest
    @MethodSource("validNames")
    void normalizesTheSameNamesOnAllThreeRestPaths(String name, String normalized) throws Exception {
        String registerEmail = newEmail();
        mvc.perform(json(post("/api/auth/register"), Map.of(
                        "fullName", name, "email", registerEmail, "password", PASSWORD)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fullName").value(normalized));
        assertThat(users.findByEmail(registerEmail).orElseThrow().getFullName()).isEqualTo(normalized);

        String createEmail = newEmail();
        mvc.perform(asAdmin(post("/api/users"), Map.of(
                        "fullName", name, "email", createEmail, "initialPassword", PASSWORD, "role", "USER")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fullName").value(normalized));
        assertThat(users.findByEmail(createEmail).orElseThrow().getFullName()).isEqualTo(normalized);

        User target = seed("Before Update", SystemRole.USER, "Unused");
        mvc.perform(asAdmin(put("/api/users/{id}", target.getId()), Map.of("fullName", name, "email", target.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value(normalized));
        assertThat(users.findById(target.getId()).orElseThrow().getFullName()).isEqualTo(normalized);
    }

    private static Stream<Arguments> validNames() {
        String maximum = "𐐀".repeat(150);
        return Stream.of(
                Arguments.of("Ян", "Ян"),
                Arguments.of("  Иван  Петров ", "Иван  Петров"),
                Arguments.of("Anne-Marie O'Neil", "Anne-Marie O'Neil"),
                Arguments.of(" Jose\u0301 D’Angelo ", "Jose\u0301 D’Angelo"),
                Arguments.of("王小明", "王小明"),
                Arguments.of(" " + maximum + " ", maximum)
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "", "  ", "Я", "𐐀", "Анна9", "Анна 😀", "<b>Лев</b>", "Анна\tМария",
            "\tАнна", "Анна\n", "Анна\rМария", "Анна\u0001", "Анна\u200D", "Анна\u00A0",
            " \u0301\u0308 ", "-’", "-Анна", "Анна--Мария", "Анна A\uFE0F", "Анна ℹ"
    })
    void rejectsInvalidNamesOnAllThreeRestPathsWithoutChangingData(String name) throws Exception {
        Map<String, String> body = new HashMap<>();
        body.put("fullName", name);
        assertRejected(body);
    }

    @Test
    void rejectsMissingAndOverlongNames() throws Exception {
        assertRejected(new HashMap<>());
        assertRejected(new HashMap<>(Map.of("fullName", " " + "𐐀".repeat(151) + " ")));
    }

    @Test
    void legacyNameRemainsUsableAndCanBeKeptOrChanged() throws Exception {
        String legacy = "  \tИмя\n123 😀  ";
        User target = seed(legacy, SystemRole.USER, passwordEncoder.encode(PASSWORD));
        mvc.perform(json(post("/api/auth/login"), Map.of("email", target.getEmail(), "password", PASSWORD)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").with(user(new CustomUserDetails(target))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value(legacy));

        String updatedEmail = newEmail();
        mvc.perform(asAdmin(put("/api/users/{id}", target.getId()), Map.of("fullName", legacy, "email", updatedEmail)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value(legacy));
        assertThat(users.findByEmail(updatedEmail).orElseThrow().getFullName()).isEqualTo(legacy);

        mvc.perform(asAdmin(put("/api/users/{id}", target.getId()), Map.of("fullName", "  Анна-Мария  ", "email", updatedEmail)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Анна-Мария"));
    }

    private void assertRejected(Map<String, String> body) throws Exception {
        String email = newEmail();
        body.put("email", email);
        body.put("password", PASSWORD);
        mvc.perform(json(post("/api/auth/register"), body)).andExpect(status().isBadRequest());
        assertThat(users.findByEmail(email)).isEmpty();

        body.remove("password");
        body.put("initialPassword", PASSWORD);
        body.put("role", "USER");
        mvc.perform(asAdmin(post("/api/users"), body)).andExpect(status().isBadRequest());
        assertThat(users.findByEmail(email)).isEmpty();

        body.remove("initialPassword");
        body.remove("role");
        User target = seed("Kept Name", SystemRole.USER, "Unused");
        mvc.perform(asAdmin(put("/api/users/{id}", target.getId()), body)).andExpect(status().isBadRequest());
        User saved = users.findById(target.getId()).orElseThrow();
        assertThat(saved.getFullName()).isEqualTo(target.getFullName());
        assertThat(saved.getEmail()).isEqualTo(target.getEmail());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Map<String, String> body) {
        return request.with(csrf()).contentType("application/json").content(objectMapper.writeValueAsBytes(body));
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request, Map<String, String> body) {
        return json(request.with(user(new CustomUserDetails(administrator))), body);
    }

    private User seed(String name, SystemRole role, String credential) {
        User user = new User();
        user.setFullName(name);
        user.setSystemRole(role);
        user.setEmail(newEmail());
        user.setCredential(credential);
        return users.save(user);
    }

    private String newEmail() {
        String email = UUID.randomUUID() + "@example.test";
        emails.add(email);
        return email;
    }
}
