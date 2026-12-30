package io.github.chaiwat123431.tracker.sterilizing;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.Callable;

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
class SterilizerLoadApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private SterilizerLoadService service;

	private LoggedInUser technician;

	private String sterilizer;

	private String barcode;

	@BeforeEach
	void prepare() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		sterilizer = api.sterilizer();
		barcode = api.inspectedSet(technician);
	}

	@Test
	void aPassStoresTheSetsWithThePendingIndicator() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician, barcode);
		api.start(load, technician)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets[0].state").value("STERILIZATION"))
			.andExpect(jsonPath("$.indicatorResult").value((Object) null));

		api.cycleResult(load, technician, "PASS")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PASSED"))
			.andExpect(jsonPath("$.indicatorResult").value("PENDING"))
			.andExpect(jsonPath("$.sets[0].state").value("STORAGE"));
	}

	@Test
	void aFailSendsTheSetsBackIntoANewRound() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician, barcode);
		api.start(load, technician);

		api.cycleResult(load, technician, "FAIL")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("FAILED"))
			.andExpect(jsonPath("$.indicatorResult").value((Object) null));

		api.get("/api/sets/" + barcode, technician)
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.rounds", hasSize(2)));
	}

	@Test
	void onlyInspectedSetsCanBeScanned() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician);

		refused(api.scan(load, technician, api.set()), 409, "SET_NOT_READY");
		refused(api.scan(load, technician, api.washedSet(technician)), 409, "INSPECTION_REQUIRED");
		refused(api.scan(load, technician, "NONE"), 404, "SET_NOT_FOUND");
	}

	@Test
	void aSetIsInOneLoadAtMostAndCanBeTakenOut() throws Exception {
		String first = api.sterilizerLoad(sterilizer, technician, barcode);
		String second = api.sterilizerLoad(sterilizer, technician);

		refused(api.scan(second, technician, barcode), 409, "SET_ALREADY_IN_LOAD");
		refused(api.delete(second + "/sets/" + barcode, technician), 404, "SET_NOT_IN_LOAD");
		api.delete(first + "/sets/" + barcode, technician).andExpect(jsonPath("$.sets", hasSize(0)));
		api.scan(second, technician, barcode).andExpect(status().isOk());
	}

	@Test
	void refusesUnknownLoadsAndMachinesOfTheWrongType() throws Exception {
		refused(api.get("/api/sterilizer-loads/0", technician), 404, "LOAD_NOT_FOUND");
		refused(api.scan("/api/sterilizer-loads/0", technician, barcode), 404, "LOAD_NOT_FOUND");
		refused(api.post("/api/sterilizer-loads", technician, "{\"machineId\": \"%s\"}".formatted(api.washer().id())),
				404, "MACHINE_NOT_FOUND");
		refused(api.post("/api/washer-loads", technician, "{\"machineId\": \"%s\"}".formatted(sterilizer)), 404,
				"MACHINE_NOT_FOUND");
	}

	@Test
	void refusesToStartAnEmptyLoadOrWithAnOldVersion() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician);
		refused(api.start(load, technician), 409, "LOAD_EMPTY");

		api.scan(load, technician, barcode);
		refused(api.post(load + "/start", technician, "{\"version\": 0}"), 409, "STALE_VERSION");
	}

	@Test
	void everyStepNeedsTheRightLoadStatus() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician, barcode);
		refused(api.cycleResult(load, technician, "PASS"), 409, "LOAD_NOT_STARTED");

		api.start(load, technician);
		refused(api.start(load, technician), 409, "LOAD_NOT_OPEN");
		refused(api.scan(load, technician, api.inspectedSet(technician)), 409, "LOAD_NOT_OPEN");
		refused(api.delete(load + "/sets/" + barcode, technician), 409, "LOAD_NOT_OPEN");
		refused(api.cycleResult(load, technician, "MAYBE"), 400, "BAD_REQUEST");

		api.cycleResult(load, technician, "PASS");
		refused(api.cycleResult(load, technician, "FAIL"), 409, "LOAD_NOT_STARTED");
	}

	@Test
	void aMachineHasOneStartedLoad() throws Exception {
		String first = api.sterilizerLoad(sterilizer, technician, barcode);
		String second = api.sterilizerLoad(sterilizer, technician, api.inspectedSet(technician));

		assertThat(together(() -> api.start(first, technician), () -> api.start(second, technician)))
			.containsExactlyInAnyOrder(200, 409);
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO sterilizer_load (machine_id, status, started_at, version) VALUES (?, 'STARTED', now(), 0)",
				sterilizer))
			.hasMessageContaining("sterilizer_load_one_started_per_machine");
	}

	@Test
	void theDatabaseAllowsAnIndicatorOnlyAfterAPass() {
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO sterilizer_load (machine_id, status, indicator_result, version)
				VALUES (?, 'OPEN', 'PENDING', 0)""", sterilizer))
			.hasMessageContaining("sterilizer_load_indicator");
	}

	@Test
	void twoDifferentCycleResultsTogether() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician, barcode);
		api.start(load, technician);

		assertThat(together(() -> api.cycleResult(load, technician, "PASS"),
				() -> api.cycleResult(load, technician, "FAIL")))
			.containsExactlyInAnyOrder(200, 409);
	}

	@Test
	void aScanFailsWhenTheLoadWasStartedMeanwhile() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician, barcode);
		String late = api.inspectedSet(technician);

		api.assertConflict(() -> service.addSet(idOf(load), late, technician),
				() -> run(() -> api.start(load, technician)));

		assertThat(api.stateOf(late, technician)).isEqualTo("INSPECTION");
	}

	@Test
	void aScanFailsWhenTheInspectionWasCorrectedMeanwhile() throws Exception {
		String load = api.sterilizerLoad(sterilizer, technician);

		api.assertConflict(() -> service.addSet(idOf(load), barcode, technician),
				() -> run(() -> api.inspect(barcode, technician, "FAIL", "Stain")));

		api.get(load, technician).andExpect(jsonPath("$.sets", hasSize(0)));
	}

	private static void run(Callable<ResultActions> request) {
		try {
			request.call().andExpect(status().isOk());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static Long idOf(String loadPath) {
		return Long.valueOf(loadPath.substring(loadPath.lastIndexOf('/') + 1));
	}

	private static void refused(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
	}

}
