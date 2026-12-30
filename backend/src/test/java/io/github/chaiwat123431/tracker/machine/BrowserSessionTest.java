package io.github.chaiwat123431.tracker.machine;

import static io.github.chaiwat123431.tracker.CsrfCookie.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import io.github.chaiwat123431.tracker.IntegrationTest;

@IntegrationTest
class BrowserSessionTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void aBrowserSessionCannotSendRecords() throws Exception {
		String username = "user-" + UUID.randomUUID();
		String password = UUID.randomUUID().toString();
		jdbc.update("INSERT INTO app_user (username, password_hash, role) VALUES (?, ?, 'SUPERVISOR')", username,
				passwordEncoder.encode(password));
		MockHttpSession session = (MockHttpSession) mockMvc
			.perform(post("/api/auth/login").param("username", username).param("password", password).with(csrf()))
			.andExpect(status().isNoContent())
			.andReturn()
			.getRequest()
			.getSession();

		mockMvc
			.perform(post("/api/machine/cycle-records").session(session)
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
	}

}
