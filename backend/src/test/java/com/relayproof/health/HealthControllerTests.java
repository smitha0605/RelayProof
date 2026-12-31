package com.relayproof.health;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.relayproof.config.SecurityConfiguration;
import com.relayproof.identity.service.IdentityService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@Import(SecurityConfiguration.class)
class HealthControllerTests {

	@MockitoBean
	private UserDetailsService userDetailsService;

	@MockitoBean
	private IdentityService identityService;

	@Autowired
	private MockMvc mockMvc;

	@Test
	void healthEndpointIsAvailableWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void unimplementedApiEndpointsAreDenied() throws Exception {
		mockMvc.perform(get("/api/v1/not-implemented"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void csrfProtectionRejectsStateChangingRequestsWithoutAToken() throws Exception {
		mockMvc.perform(post("/api/v1/health"))
				.andExpect(status().isForbidden());
	}
}
