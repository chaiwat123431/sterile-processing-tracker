package io.github.chaiwat123431.tracker.user;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import io.github.chaiwat123431.tracker.IntegrationTest;

@IntegrationTest
@ActiveProfiles("demo")
class DemoUsersTest {

	private static final String PASSWORD = UUID.randomUUID().toString();

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void demoPassword(DynamicPropertyRegistry registry) {
		registry.add("demo.password", () -> PASSWORD);
	}

	@ParameterizedTest
	@ValueSource(strings = { "demo-technician", "demo-supervisor" })
	void demoUsersCanLogInWithTheProfile(String username) throws Exception {
		mockMvc.perform(post("/api/auth/login").param("username", username).param("password", PASSWORD).with(csrf()))
			.andExpect(status().isNoContent());
	}

}
