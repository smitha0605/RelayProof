package com.relayproof.identity;

import com.relayproof.identity.bootstrap.InitialAdminBootstrapProperties;
import com.relayproof.identity.bootstrap.InitialAdminBootstrapService;
import com.relayproof.identity.dto.CreateUserRequest;
import com.relayproof.identity.dto.UserCreatedResponse;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.repository.TeamRepository;
import com.relayproof.activity.repository.ActivityEventRepository;
import com.relayproof.activity.repository.AuditEventRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.identity.service.IdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(
        named = "RELAYPROOF_TEST_DB_URL",
        matches = ".+"
)
class PostgresIdentityIntegrationTests {

    private static final String TEST_EMAIL_PREFIX = "identity-it-";
    private static final String TEST_TEAM_NAME = "RelayProof identity integration test team";
    private static final String TEST_ADMIN_EMAIL =
            TEST_EMAIL_PREFIX + "admin@example.test";
    private static final String TEST_ADMIN_PASSWORD =
            "Synthetic-Initial-Admin-Password-2026";
    private static final String DEFAULT_APPLICATION_DATABASE_URL =
            "jdbc:postgresql://localhost:5432/relayproof";

    @Autowired
    private InitialAdminBootstrapService bootstrapService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ActivityEventRepository activityEventRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${local.server.port}")
    private int serverPort;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PostgresIdentityIntegrationTests::testDatabaseUrl);
        registry.add("spring.datasource.username",
                () -> requiredEnvironmentVariable("RELAYPROOF_TEST_DB_USERNAME"));
        registry.add("spring.datasource.password",
                () -> requiredEnvironmentVariable("RELAYPROOF_TEST_DB_PASSWORD"));
        registry.add("relayproof.bootstrap.enabled", () -> "false");
    }

    @BeforeEach
    void removePriorTestFixtures() {
        teamRepository.findAllByName(TEST_TEAM_NAME)
                .forEach(team -> {
                    auditEventRepository.deleteAllByTeamId(team.getId());
                    activityEventRepository.deleteAllForTeamId(team.getId());
                });
        appUserRepository.deleteAll(
                appUserRepository.findAllByEmailStartingWith(TEST_EMAIL_PREFIX)
        );
        teamRepository.deleteAll(teamRepository.findAllByName(TEST_TEAM_NAME));
    }

    @Test
    void bootstrapCreatesHashedInitialAdminAndDoesNotRepeat() {
        InitialAdminBootstrapProperties properties = bootstrapProperties();

        assertTrue(bootstrapService.createInitialAdmin(properties));
        properties.setAdminPassword(null);
        assertFalse(bootstrapService.createInitialAdmin(properties));

        AppUser admin = appUserRepository.findByEmailIgnoreCase(TEST_ADMIN_EMAIL)
                .orElseThrow();
        assertEquals(Role.ADMIN, admin.getRole());
        assertTrue(admin.isMustChangePassword());
        assertTrue(admin.isActive());
        assertTrue(passwordEncoder.matches(TEST_ADMIN_PASSWORD, admin.getPasswordHash()));
        assertNotEquals(TEST_ADMIN_PASSWORD, admin.getPasswordHash());
        assertEquals(1, teamRepository.findAllByName(TEST_TEAM_NAME).size());
        assertEquals(1, appUserRepository.count());
    }

    @Test
    void missingBootstrapConfigurationFailsWithoutCreatingAccounts() {
        InitialAdminBootstrapProperties properties = new InitialAdminBootstrapProperties();
        properties.setEnabled(true);

        assertThrows(
                IllegalStateException.class,
                () -> bootstrapService.createInitialAdmin(properties)
        );
        assertEquals(0, appUserRepository.count());
        assertEquals(0, teamRepository.findAllByName(TEST_TEAM_NAME).size());
    }

    @Test
    void concurrentBootstrapCreatesExactlyOneAdministrator() throws Exception {
        InitialAdminBootstrapProperties properties = bootstrapProperties();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int index = 0; index < 2; index++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return bootstrapService.createInitialAdmin(properties);
                }));
            }
            start.countDown();

            int createdCount = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    createdCount++;
                }
            }

            assertEquals(1, createdCount);
            assertEquals(1, appUserRepository.count());
            assertTrue(appUserRepository.existsByRole(Role.ADMIN));
            assertEquals(1, teamRepository.findAllByName(TEST_TEAM_NAME).size());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void accountCreationNormalizesEmailAndHandlesDuplicateAddresses() {
        bootstrapService.createInitialAdmin(bootstrapProperties());
        CustomUserPrincipal admin = new CustomUserPrincipal(
                appUserRepository.findByEmailIgnoreCase(TEST_ADMIN_EMAIL).orElseThrow()
        );

        UserCreatedResponse created = identityService.createAccount(
                admin,
                new CreateUserRequest(
                        "Relay Engineer",
                        "  Identity-IT-Engineer@Example.Test ",
                        Role.ENGINEER,
                        null
                )
        );

        assertEquals("identity-it-engineer@example.test", created.email());
        assertTrue(created.mustChangePassword());
        assertNotNull(created.temporaryPassword());

        AppUser stored = appUserRepository
                .findByEmailIgnoreCase("identity-it-engineer@example.test")
                .orElseThrow();
        assertTrue(passwordEncoder.matches(
                created.temporaryPassword(),
                stored.getPasswordHash()
        ));
        assertNotEquals(created.temporaryPassword(), stored.getPasswordHash());
        assertEquals(Role.ENGINEER, stored.getRole());

        UserCreatedResponse secondAdmin = identityService.createAccount(
                admin,
                new CreateUserRequest(
                        "Another Administrator",
                        "identity-it-another-admin@example.test",
                        Role.ADMIN,
                        "Synthetic-Temporary-Admin-Password"
                )
        );
        assertEquals(Role.ADMIN, secondAdmin.role());
        assertTrue(secondAdmin.mustChangePassword());

        ResponseStatusException duplicate = assertThrows(
                ResponseStatusException.class,
                () -> identityService.createAccount(
                        admin,
                        new CreateUserRequest(
                                "Duplicate",
                                "IDENTITY-IT-ENGINEER@example.test",
                                Role.ADMIN,
                                null
                        )
                )
        );
        assertEquals(409, duplicate.getStatusCode().value());
    }

    @Test
    void databaseAuthenticationEnforcesFirstPasswordChangeAndPersistsUpdatedPrincipal()
            throws Exception {
        bootstrapService.createInitialAdmin(bootstrapProperties());
        CsrfSession beforeLogin = csrfSession(null);

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .session(beforeLogin.session())
                        .header(beforeLogin.headerName(), beforeLogin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginPayload(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(session);

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));
        mockMvc.perform(get("/api/v1/users").session(session))
                .andExpect(status().isForbidden());

        CsrfSession passwordCsrf = csrfSession(session);
        mockMvc.perform(post("/api/v1/auth/password")
                        .session(session)
                        .header(passwordCsrf.headerName(), passwordCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordPayload(
                                TEST_ADMIN_PASSWORD,
                                "Changed-Synthetic-Password-2026"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        CsrfSession accountCsrf = csrfSession(session);
        mockMvc.perform(post("/api/v1/users")
                        .session(session)
                        .header(accountCsrf.headerName(), accountCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"New Engineer","email":"identity-it-engineer@example.test","role":"ENGINEER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.temporaryPassword").isNotEmpty())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(post("/api/v1/users")
                        .session(session)
                        .header(accountCsrf.headerName(), accountCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Duplicate Engineer","email":"IDENTITY-IT-ENGINEER@example.test","role":"ENGINEER"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("An account with this email already exists"));
    }

    @Test
    void realHttpSessionIdRotatesWhenDatabaseAuthenticationSucceeds() throws Exception {
        bootstrapService.createInitialAdmin(bootstrapProperties());

        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .build();
        URI csrfUri = URI.create("http://localhost:" + serverPort + "/api/v1/auth/csrf");
        HttpResponse<String> csrfResponse = client.send(
                HttpRequest.newBuilder(csrfUri).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, csrfResponse.statusCode());

        JsonNode csrf = objectMapper.readTree(csrfResponse.body());
        String oldSessionId = sessionCookie(cookies);
        HttpRequest loginRequest = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + serverPort + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header(csrf.get("headerName").asString(), csrf.get("token").asString())
                .POST(HttpRequest.BodyPublishers.ofString(
                        objectMapper.writeValueAsString(
                                new LoginPayload(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD))))
                .build();

        HttpResponse<String> loginResponse = client.send(
                loginRequest,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(200, loginResponse.statusCode());
        assertNotEquals(oldSessionId, sessionCookie(cookies));
    }

    @Test
    void invalidAndInactiveDatabaseAccountsShareGenericLoginFailure() throws Exception {
        bootstrapService.createInitialAdmin(bootstrapProperties());

        CsrfSession invalidCsrf = csrfSession(null);
        mockMvc.perform(post("/api/v1/auth/login")
                        .session(invalidCsrf.session())
                        .header(invalidCsrf.headerName(), invalidCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginPayload("not-present@example.test", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));

        AppUser admin = appUserRepository.findByEmailIgnoreCase(TEST_ADMIN_EMAIL)
                .orElseThrow();
        admin.setActive(false);
        appUserRepository.saveAndFlush(admin);

        CsrfSession inactiveCsrf = csrfSession(null);
        mockMvc.perform(post("/api/v1/auth/login")
                        .session(inactiveCsrf.session())
                        .header(inactiveCsrf.headerName(), inactiveCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginPayload(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    // Uses a real HTTP client because MockMvc does not perform the /error dispatch.
    @Test
    void malformedRequestBodyIsReportedAsBadRequest() throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .build();
        HttpResponse<String> csrfResponse = client.send(
                HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + serverPort + "/api/v1/auth/csrf")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        JsonNode csrf = objectMapper.readTree(csrfResponse.body());

        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder(URI.create(
                                "http://localhost:" + serverPort + "/api/v1/auth/login"))
                        .header("Content-Type", "application/json")
                        .header(csrf.get("headerName").asString(), csrf.get("token").asString())
                        .POST(HttpRequest.BodyPublishers.ofString("{not json"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(400, response.statusCode());
    }

    private InitialAdminBootstrapProperties bootstrapProperties() {
        InitialAdminBootstrapProperties properties =
                new InitialAdminBootstrapProperties();
        properties.setEnabled(true);
        properties.setTeamName(TEST_TEAM_NAME);
        properties.setAdminFullName("Identity Test Admin");
        properties.setAdminEmail("  " + TEST_ADMIN_EMAIL.toUpperCase(Locale.ROOT) + " ");
        properties.setAdminPassword(TEST_ADMIN_PASSWORD);
        return properties;
    }

    private CsrfSession csrfSession(MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) {
            request.session(session);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfSession(
                (MockHttpSession) result.getRequest().getSession(false),
                body.get("headerName").asString(),
                body.get("token").asString()
        );
    }

    private static String testDatabaseUrl() {
        String url = requiredEnvironmentVariable("RELAYPROOF_TEST_DB_URL");
        return PostgresTestDatabaseUrlGuard.requireIsolatedTestUrl(
                url,
                applicationDatabaseUrl()
        );
    }

    private static String applicationDatabaseUrl() {
        String configuredUrl = System.getProperty("spring.datasource.url");
        if (configuredUrl == null || configuredUrl.isBlank()) {
            configuredUrl = System.getenv("SPRING_DATASOURCE_URL");
        }
        if (configuredUrl == null || configuredUrl.isBlank()) {
            configuredUrl = System.getProperty("DB_URL");
        }
        if (configuredUrl == null || configuredUrl.isBlank()) {
            configuredUrl = System.getenv("DB_URL");
        }
        return configuredUrl == null || configuredUrl.isBlank()
                ? DEFAULT_APPLICATION_DATABASE_URL
                : configuredUrl;
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured to run PostgreSQL integration tests.");
        }
        return value;
    }

    private String sessionCookie(CookieManager cookies) {
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> "JSESSIONID".equalsIgnoreCase(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Session cookie was not set."));
    }

    private record CsrfSession(
            MockHttpSession session,
            String headerName,
            String token) {
    }

    private record LoginPayload(String email, String password) {
    }

    private record PasswordPayload(String currentPassword, String newPassword) {
    }
}
