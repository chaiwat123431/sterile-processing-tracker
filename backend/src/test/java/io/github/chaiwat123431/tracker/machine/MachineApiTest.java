package io.github.chaiwat123431.tracker.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.TestApi.Washer;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class MachineApiTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	private LoggedInUser technician;

	private LoggedInUser supervisor;

	@BeforeEach
	void createUsers() {
		technician = users.create(Role.TECHNICIAN);
		supervisor = users.create(Role.SUPERVISOR);
	}

	@Test
	void theApiKeyIsShownOnceAndStoredAsAHash() throws Exception {
		Washer washer = api.washer();

		String list = api.get("/api/machines", technician)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].id", hasItem(washer.id())))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(list).doesNotContain(washer.apiKey()).doesNotContainIgnoringCase("key");

		Map<String, Object> row = jdbc.queryForMap("SELECT * FROM machine WHERE id = ?", washer.id());
		assertThat(row).containsEntry("api_key_hash", ApiKeys.hash(washer.apiKey()));
		assertThat(row.values()).doesNotContain(washer.apiKey());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE entity_id = ? AND after_state::text LIKE ?",
				Integer.class, washer.id(), "%" + washer.apiKey() + "%"))
			.isZero();
	}

	@Test
	void onlyASupervisorRegistersAWasher() throws Exception {
		api.post("/api/machines/washers", technician, "{\"id\": \"WD-NEW\"}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void aSterilizerGetsNoApiKey() throws Exception {
		api.post("/api/machines/sterilizers", technician, "{\"id\": \"ST-NEW\"}").andExpect(status().isForbidden());
		api.post("/api/machines/sterilizers", supervisor, "{\"id\": \"ST-NEW\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.type").value("STERILIZER"))
			.andExpect(jsonPath("$.apiKey").doesNotExist());
	}

	@Test
	void registeringAnIdTwiceKeepsTheFirstKey() throws Exception {
		Washer washer = api.washer();

		api.post("/api/machines/washers", supervisor, "{\"id\": \"%s\"}".formatted(washer.id()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("MACHINE_ID_TAKEN"));

		// The first key still opens the endpoint: the empty record is refused, not the key.
		api.sendRecord(washer.apiKey(), "{}").andExpect(status().isUnprocessableContent());
	}

	@Test
	void refusesAnInvalidId() throws Exception {
		api.post("/api/machines/washers", supervisor, "{\"id\": \"has space\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.id").exists());
	}

	@Test
	void theRecordEndpointNeedsAValidKey() throws Exception {
		api.sendRecord("wrong", "{}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
		mockMvc.perform(post("/api/machine/cycle-records").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
	}

	@Test
	void anApiKeyDoesNotOpenTheEndpointsForUsers() throws Exception {
		mockMvc.perform(get("/api/sets").header("X-API-Key", api.washer().apiKey()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("NOT_LOGGED_IN"));
	}

	@Test
	void theRecordEndpointCreatesNoSession() throws Exception {
		assertThat(api.sendRecord(api.washer().apiKey(), "{}").andReturn().getRequest().getSession(false)).isNull();
	}

	@Test
	void theDatabaseRequiresAKeyForAWasherOnly() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO machine VALUES ('WD-NO-KEY', 'WASHER', NULL)"))
			.hasMessageContaining("machine_check");
		assertThatThrownBy(() -> jdbc.update("INSERT INTO machine VALUES ('ST-KEY', 'STERILIZER', 'hash')"))
			.hasMessageContaining("machine_check");
	}

}
