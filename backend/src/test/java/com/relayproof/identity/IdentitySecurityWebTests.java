package com.relayproof.identity;

import com.relayproof.config.SecurityConfiguration;
import com.relayproof.common.ApiExceptionHandler;
import com.relayproof.health.HealthController;
import com.relayproof.identity.controller.AuthenticationController;
import com.relayproof.identity.controller.UserController;
import com.relayproof.identity.dto.CreateUserRequest;
import com.relayproof.identity.dto.UserCreatedResponse;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.entity.Team;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.identity.service.IdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        HealthController.class,
        AuthenticationController.class,
        UserController.class
})
@org.springframework.context.annotation.Import({
        SecurityConfiguration.class,
        ApiExceptionHandler.class, com.relayproof.identity.security.LoginAttemptLimiter.class
})
class IdentitySecurityWebTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private IdentityService identityService;

    @MockitoSpyBean
    private SessionAuthenticationStrategy sessionAuthenticationStrategy;

    @BeforeEach
    void resetMocks() {
        reset(authenticationManager, identityService);
        when(identityService.isActiveAccount(any())).thenReturn(true);
        when(identityService.mayUseProtectedApi(any())).thenReturn(true);
        when(identityService.mayAdministerUsers(any())).thenReturn(true);
    }

    @Test
    void validLoginRotatesSessionIdPersistsContextAndRotatesCsrfToken() throws Exception {
        CustomUserPrincipal principal = principal(Role.ADMIN, false);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal,
                null,
                principal.getAuthorities()
        );
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authentication);

        CsrfSession csrfSession = csrfSession();
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .session(csrfSession.session())
                        .header(csrfSession.headerName(), csrfSession.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":" ADMIN@example.test ","password":"correct-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@example.test"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(session);
        verify(sessionAuthenticationStrategy).onAuthentication(
                same(authentication),
                any(jakarta.servlet.http.HttpServletRequest.class),
                any(jakarta.servlet.http.HttpServletResponse.class)
        );

        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        verify(identityService).recordLoginSuccess(principal);

        MvcResult refreshedCsrf = mockMvc.perform(get("/api/v1/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode newCsrf = objectMapper.readTree(refreshedCsrf.getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertNotEquals(
                csrfSession.token(),
                newCsrf.get("token").asString()
        );
    }

    @Test
    void invalidAndInactiveLoginsReturnTheSameGenericStatus() throws Exception {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException(
                        "internal detail must not be returned"));

        CsrfSession invalidCsrf = csrfSession();
        mockMvc.perform(post("/api/v1/auth/login")
                        .session(invalidCsrf.session())
                        .header(invalidCsrf.headerName(), invalidCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"missing@example.test","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        verify(identityService).recordLoginFailure("missing@example.test");

        reset(authenticationManager);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new DisabledException("account disabled"));

        CsrfSession inactiveCsrf = csrfSession();
        mockMvc.perform(post("/api/v1/auth/login")
                        .session(inactiveCsrf.session())
                        .header(inactiveCsrf.headerName(), inactiveCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"inactive@example.test","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        verify(identityService).recordLoginFailure("inactive@example.test");
    }

    @Test
    void passwordChangeUpdatesTheResponseAndPersistedPrincipal() throws Exception {
        CustomUserPrincipal firstLoginPrincipal = principal(Role.ENGINEER, true);
        CustomUserPrincipal changedPrincipal = principal(Role.ENGINEER, false);
        when(identityService.changePassword(
                eq(firstLoginPrincipal),
                any()
        )).thenReturn(changedPrincipal);

        MvcResult changeResult = mockMvc.perform(post("/api/v1/auth/password")
                        .with(user(firstLoginPrincipal))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"temporary-password","newPassword":"new-secure-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) changeResult.getRequest().getSession(false);
        assertNotNull(session);
        mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));
    }

    @Test
    void firstLoginAdminCannotCreateAccountsUntilPasswordChanges() throws Exception {
        when(identityService.mayAdministerUsers(any())).thenReturn(false);
        mockMvc.perform(post("/api/v1/users")
                        .with(user(principal(Role.ADMIN, true)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Engineer","email":"engineer@example.test","role":"ENGINEER"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateAccountsAndEngineerCannot() throws Exception {
        UserCreatedResponse created = new UserCreatedResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Engineer",
                "engineer@example.test",
                Role.ENGINEER,
                true,
                true,
                Instant.parse("2026-12-16T00:00:00Z"),
                "generated-temporary-credential"
        );
        when(identityService.createAccount(any(), any())).thenReturn(created);

        mockMvc.perform(post("/api/v1/users")
                        .with(user(principal(Role.ADMIN, false)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":" Engineer ","email":" ENGINEER@Example.Test ","role":"ENGINEER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.temporaryPassword")
                        .value("generated-temporary-credential"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        when(identityService.mayAdministerUsers(any())).thenReturn(false);
        mockMvc.perform(post("/api/v1/users")
                        .with(user(principal(Role.ENGINEER, false)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Another","email":"another@example.test","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        ArgumentCaptor<CreateUserRequest> requestCaptor =
                ArgumentCaptor.forClass(CreateUserRequest.class);
        verify(identityService).createAccount(any(), requestCaptor.capture());
        assertEquals("engineer@example.test", requestCaptor.getValue().email());
        assertEquals("Engineer", requestCaptor.getValue().fullName());
    }

    @Test
    void logoutInvalidatesTheSession() throws Exception {
        CustomUserPrincipal principal = principal(Role.ADMIN, false);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        principal.getAuthorities()
                ));

        CsrfSession initialCsrf = csrfSession();
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .session(initialCsrf.session())
                        .header(initialCsrf.headerName(), initialCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.test","password":"correct-password"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        CsrfSession logoutCsrf = csrfSession(session);
        mockMvc.perform(post("/api/v1/auth/logout")
                        .session(session)
                        .header(logoutCsrf.headerName(), logoutCsrf.token()))
                .andExpect(status().isNoContent());

        org.junit.jupiter.api.Assertions.assertTrue(session.isInvalid());
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void stateChangingRequestsRequireCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .with(user(principal(Role.ADMIN, false)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Engineer","email":"engineer@example.test","role":"ENGINEER"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void handoffEvidenceAndDashboardRoutesRequireChangedPasswordAuthentication()
            throws Exception {
        mockMvc.perform(get("/api/v1/handoffs/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/evidence/" + UUID.randomUUID() + "/download"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard"))
                .andExpect(status().isUnauthorized());

        CustomUserPrincipal firstLogin = principal(Role.ENGINEER, true);
        when(identityService.mayUseProtectedApi(firstLogin.getId())).thenReturn(false);
        mockMvc.perform(get("/api/v1/handoffs/" + UUID.randomUUID())
                        .with(user(firstLogin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/evidence/" + UUID.randomUUID() + "/download")
                        .with(user(firstLogin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard")
                        .with(user(firstLogin)))
                .andExpect(status().isForbidden());
    }

    private CsrfSession csrfSession() throws Exception {
        return csrfSession(null);
    }

    private CsrfSession csrfSession(MockHttpSession existingSession) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (existingSession != null) {
            request.session(existingSession);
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

    private CustomUserPrincipal principal(Role role, boolean mustChangePassword) {
        AppUser user = new AppUser(
                new Team("Web test team"),
                "Web Test User",
                "admin@example.test",
                "not-a-real-password-hash",
                role
        );
        user.setMustChangePassword(mustChangePassword);
        return new CustomUserPrincipal(user);
    }

    private record CsrfSession(
            MockHttpSession session,
            String headerName,
            String token) {
    }
}
