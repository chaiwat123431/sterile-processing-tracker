package io.github.chaiwat123431.tracker.sterilizing;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class IssueApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	private LoggedInUser technician;

	private String barcode;

	@BeforeEach
	void storeASet() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		barcode = api.storedSet(technician);
	}

	@Test
	void issuingWarnsAndAuditsThatTheIndicatorIsPending() throws Exception {
		issue(barcode, "CASE-0001").andExpect(status().isOk())
			.andExpect(jsonPath("$.indicatorResult").value("PENDING"))
			.andExpect(jsonPath("$.warning", containsString("pending")));

		api.get("/api/sets/" + barcode, technician)
			.andExpect(jsonPath("$.state").value("IN_USE"))
			.andExpect(jsonPath("$.rounds[0].caseReference").value("CASE-0001"))
			.andExpect(jsonPath("$.rounds[0].usedAt").exists());
		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$[-1].action").value("SET_ISSUED"))
			.andExpect(jsonPath("$[-1].user").value(technician.getUsername()))
			.andExpect(jsonPath("$[-1].after.caseReference").value("CASE-0001"))
			.andExpect(jsonPath("$[-1].after.indicator").value("PENDING"));
	}

	@Test
	void issuingAfterAPassedIndicatorGivesNoWarning() throws Exception {
		setIndicator("PASS");

		issue(barcode, "CASE-0001").andExpect(status().isOk())
			.andExpect(jsonPath("$.indicatorResult").value("PASS"))
			.andExpect(jsonPath("$.warning").value((Object) null));
	}

	@Test
	void refusesASetWhoseIndicatorFailed() throws Exception {
		setIndicator("FAIL");

		refused(issue(barcode, "CASE-0001"), "INDICATOR_FAILED");
		assertThat(api.stateOf(barcode, technician)).isEqualTo("STORAGE");
	}

	@ParameterizedTest
	@ValueSource(strings = { "Jane Doe", "CASE-1", "CASE-00001", "case-0001", "CASE-0001 Jane", "CASE-JANE", "" })
	void refusesAnythingThatIsNotACaseNumber(String reference) throws Exception {
		issue(barcode, reference).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.caseReference").exists());

		assertThatThrownBy(() -> jdbc.update("""
				UPDATE reprocessing_round SET case_reference = ?, used_at = now()
				WHERE set_id = (SELECT id FROM instrument_set WHERE barcode = ?)""", reference, barcode))
			.hasMessageContaining("round_case_reference_format");
	}

	@Test
	void refusesSetsThatAreNotReady() throws Exception {
		refused(issue(api.set(), "CASE-0001"), "SET_NOT_STERILE");
		refused(issue(api.inspectedSet(technician), "CASE-0001"), "SET_NOT_STERILE");

		issue(barcode, "CASE-0001").andExpect(status().isOk());
		refused(issue(barcode, "CASE-0002"), "TRANSITION_NOT_ALLOWED");
	}

	@Test
	void refusesAStaleVersionAndTheGeneralEndpoint() throws Exception {
		refused(api.post("/api/sets/" + barcode + "/issue", technician,
				"{\"caseReference\": \"CASE-0001\", \"version\": 0}"), "STALE_VERSION");
		refused(api.post("/api/sets/" + barcode + "/state", technician,
				"{\"state\": \"IN_USE\", \"version\": %d}".formatted(api.versionOf(barcode, technician))),
				"OTHER_ENDPOINT_REQUIRED");
	}

	@Test
	void aSetGoesToOneCaseOnly() throws Exception {
		assertThat(together(() -> issue(barcode, "CASE-0001"), () -> issue(barcode, "CASE-0002")))
			.containsExactlyInAnyOrder(200, 409);

		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM audit_event WHERE action = 'SET_ISSUED'
				AND entity_id = (SELECT id::text FROM instrument_set WHERE barcode = ?)""", Integer.class, barcode))
			.isEqualTo(1);
	}

	@Test
	void theDatabaseRequiresASterilizerLoadBeforeUse() throws Exception {
		assertThatThrownBy(() -> jdbc.update("""
				UPDATE reprocessing_round SET case_reference = 'CASE-0001', used_at = now()
				WHERE set_id = (SELECT id FROM instrument_set WHERE barcode = ?)""", api.set()))
			.hasMessageContaining("round_used_after_sterilization");
	}

	// There is no endpoint for indicator results yet.
	private void setIndicator(String result) {
		jdbc.update("""
				UPDATE sterilizer_load SET indicator_result = ? WHERE id = (
				    SELECT sterilizer_load_id FROM reprocessing_round
				    WHERE set_id = (SELECT id FROM instrument_set WHERE barcode = ?))""", result, barcode);
	}

	private ResultActions issue(String barcode, String caseReference) throws Exception {
		return api.post("/api/sets/" + barcode + "/issue", technician, """
				{"caseReference": "%s", "version": %d}""".formatted(caseReference,
				api.versionOf(barcode, technician)));
	}

	private static void refused(ResultActions result, String code) throws Exception {
		result.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
	}

}
