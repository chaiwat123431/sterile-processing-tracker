package io.github.chaiwat123431.tracker.user;

import static org.assertj.core.api.Assertions.assertThat;
import static io.github.chaiwat123431.tracker.CsrfCookie.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import io.github.chaiwat123431.tracker.IntegrationTest;
import jakarta.servlet.http.Cookie;

@IntegrationTest
class LoginTest {

	private final String password = UUID.randomUUID().toString();

	private final String username = "user-" + UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AppUserRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void createUser() {
		users.save(new AppUser(username, passwordEncoder.encode(password), Role.TECHNICIAN, false));
	}

	@Test
	void logsInAndOutWithTheTokenFromTheCookie() throws Exception {
		Cookie token = mockMvc.perform(get("/api/auth/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();

		MockHttpSession session = (MockHttpSession) mockMvc
			.perform(post("/api/auth/login").param("username", username)
				.param("password", password)
				.cookie(token)
				.header("X-XSRF-TOKEN", token.getValue()))
			.andExpect(status().isNoContent())
			.andReturn()
			.getRequest()
			.getSession();

		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.username").value(username))
			.andExpect(jsonPath("$.role").value("TECHNICIAN"))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());

		mockMvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void theTokenCookieIsSecureOverHttps() throws Exception {
		Cookie token = mockMvc.perform(get("/api/auth/me").secure(true)).andReturn().getResponse().getCookie("XSRF-TOKEN");

		assertThat(token).isNotNull();
		assertThat(token.getSecure()).isTrue();
		assertThat(token.getAttribute("SameSite")).isEqualTo("Lax");
	}

	@Test
	void refusesAWrongPassword() throws Exception {
		mockMvc.perform(post("/api/auth/login").param("username", username).param("password", "wrong").with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
	}

	@Test
	void anUnknownUserGetsTheSameAnswerAsAWrongPassword() throws Exception {
		mockMvc.perform(post("/api/auth/login").param("username", "nobody").param("password", "wrong").with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
	}

	@Test
	void refusesRequestsWithoutASession() throws Exception {
		mockMvc.perform(get("/api/auth/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("NOT_LOGGED_IN"));
		mockMvc.perform(get("/no/such/path")).andExpect(status().isUnauthorized());
	}

	@Test
	void refusesAChangeWithoutACsrfToken() throws Exception {
		mockMvc.perform(post("/api/auth/login").param("username", username).param("password", password))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
		mockMvc.perform(post("/api/auth/logout").with(user(loggedIn(Role.TECHNICIAN))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
	}

	@Test
	void onlyASupervisorReachesASupervisorEndpoint() throws Exception {
		mockMvc.perform(get("/test/supervisor-only").with(user(loggedIn(Role.TECHNICIAN))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mockMvc.perform(get("/test/supervisor-only").with(user(loggedIn(Role.SUPERVISOR)))).andExpect(status().isOk());
	}

	@Test
	void theDefaultProfileCreatesNoDemoUsers() {
		assertThat(users.findByUsername("demo-technician")).isEmpty();
		assertThat(users.findByUsername("demo-supervisor")).isEmpty();
	}

	@Test
	void aDemoUserLeftInTheDatabaseCannotLogInWithoutTheProfile() throws Exception {
		String demoUser = "demo-" + UUID.randomUUID();
		users.save(new AppUser(demoUser, passwordEncoder.encode(password), Role.SUPERVISOR, true));

		mockMvc.perform(post("/api/auth/login").param("username", demoUser).param("password", password).with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
	}

	private LoggedInUser loggedIn(Role role) {
		return new LoggedInUser(new AppUser("test", "unused", role, false), true);
	}

}
