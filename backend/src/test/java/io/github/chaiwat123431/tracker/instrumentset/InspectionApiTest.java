package io.github.chaiwat123431.tracker.instrumentset;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class InspectionApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	private LoggedInUser technician;

	private String barcode;

	@BeforeEach
	void washASet() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		barcode = api.washedSet(technician);
	}

	@Test
	void aPassIsRecordedOnTheRound() throws Exception {
		api.inspect(barcode, technician, "PASS", null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value("INSPECTION"))
			.andExpect(jsonPath("$.rounds[0].inspectionResult").value("PASS"));

		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$[4].action").value("SET_INSPECTED"))
			.andExpect(jsonPath("$[4].after.inspection").value("PASS"));
	}

	@Test
	void aFailStartsANewRoundWithoutAnInspection() throws Exception {
		api.inspect(barcode, technician, "FAIL", "Stain on the forceps")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.rounds", hasSize(2)))
			.andExpect(jsonPath("$.rounds[0].inspectionResult").value("FAIL"))
			.andExpect(jsonPath("$.rounds[1].inspectionResult").value((Object) null));

		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$[5].action").value("SET_STATE_CHANGED"))
			.andExpect(jsonPath("$[5].reason").value("Stain on the forceps"));
	}

	@Test
	void refusesInvalidInspections() throws Exception {
		refused(api.inspect(barcode, technician, "FAIL", null), 400, "REASON_REQUIRED");
		refused(api.inspect(barcode, technician, "MAYBE", null), 400, "BAD_REQUEST");
		refused(api.inspect(api.set(), technician, "PASS", null), 409, "SET_NOT_READY");
		refused(api.post("/api/sets/" + barcode + "/inspection", technician, "{\"result\": \"PASS\", \"version\": 99}"),
				409, "STALE_VERSION");
		refused(api.post("/api/sets/" + barcode + "/state", technician,
				"{\"state\": \"DECONTAMINATION\", \"version\": 2, \"reason\": \"Stain\"}"), 409,
				"OTHER_ENDPOINT_REQUIRED");
	}

	@Test
	void aPassCanBeCorrectedOnlyWhileTheSetIsNotInALoad() throws Exception {
		api.inspect(barcode, technician, "PASS", null);
		refused(api.inspect(barcode, technician, "PASS", null), 409, "ALREADY_INSPECTED");
		String load = api.sterilizerLoad(api.sterilizer(), technician, barcode);
		refused(api.inspect(barcode, technician, "FAIL", "Stain"), 409, "SET_ALREADY_IN_LOAD");

		api.delete(load + "/sets/" + barcode, technician);
		api.inspect(barcode, technician, "FAIL", "Stain").andExpect(status().isOk());
	}

	@Test
	void onlyOneOfTwoInspectionsTogetherCounts() throws Exception {
		assertThat(together(() -> api.inspect(barcode, technician, "PASS", null),
				() -> api.inspect(barcode, technician, "PASS", null)))
			.containsExactlyInAnyOrder(200, 409);
	}

	@Test
	void theDatabaseRequiresAPassBeforeASterilizerLoad() throws Exception {
		String load = api.sterilizerLoad(api.sterilizer(), technician);

		assertThatThrownBy(() -> jdbc.update("""
				UPDATE reprocessing_round SET sterilizer_load_id = ?
				WHERE set_id = (SELECT id FROM instrument_set WHERE barcode = ?)""",
				Long.valueOf(load.substring(load.lastIndexOf('/') + 1)), barcode))
			.hasMessageContaining("round_sterilized_after_inspection");
	}

	private static void refused(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
	}

}
