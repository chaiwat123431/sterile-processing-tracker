package io.github.chaiwat123431.tracker.washing;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.TestApi.Washer;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class WasherLoadApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private WasherLoadService service;

	private LoggedInUser technician;

	private Washer washer;

	private String barcode;

	@BeforeEach
	void prepare() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		washer = api.washer();
		barcode = api.set();
	}

	@Test
	void startingALoadMovesItsSetsToWashing() throws Exception {
		String other = api.set();
		String load = api.washerLoad(washer, technician, barcode, other);
		assertThat(api.stateOf(barcode, technician)).isEqualTo("DECONTAMINATION");

		api.start(load, technician)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("STARTED"))
			.andExpect(jsonPath("$.startedAt").exists())
			.andExpect(jsonPath("$.sets", hasSize(2)))
			.andExpect(jsonPath("$.sets[0].state").value("WASHING"))
			.andExpect(jsonPath("$.sets[1].state").value("WASHING"));
		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$[1].action").value("SET_ADDED_TO_LOAD"))
			.andExpect(jsonPath("$[2].action").value("SET_STATE_CHANGED"))
			.andExpect(jsonPath("$[2].user").value(technician.getUsername()));
	}

	@Test
	void aSetCanBeTakenOutOfAnOpenLoad() throws Exception {
		String load = api.washerLoad(washer, technician, barcode);

		api.delete(load + "/sets/" + barcode, technician)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets", hasSize(0)));
		refused(api.delete(load + "/sets/" + barcode, technician), 404, "SET_NOT_IN_LOAD");

		api.washerLoad(washer, technician, barcode);
	}

	@Test
	void refusesUnknownMachinesLoadsAndSets() throws Exception {
		refused(api.post("/api/washer-loads", technician, "{\"machineId\": \"NONE\"}"), 404, "MACHINE_NOT_FOUND");
		refused(api.get("/api/washer-loads/0", technician), 404, "LOAD_NOT_FOUND");
		refused(api.scan("/api/washer-loads/0", technician, barcode), 404, "LOAD_NOT_FOUND");
		refused(api.scan(api.washerLoad(washer, technician), technician, "NONE"), 404, "SET_NOT_FOUND");
	}

	@Test
	void aSetIsInOneLoadAtMost() throws Exception {
		String load = api.washerLoad(washer, technician, barcode);

		refused(api.scan(load, technician, barcode), 409, "SET_ALREADY_IN_LOAD");
		refused(api.scan(api.washerLoad(washer, technician), technician, barcode), 409, "SET_ALREADY_IN_LOAD");
	}

	@Test
	void refusesASetThatIsNotInDecontamination() throws Exception {
		jdbc.update("UPDATE instrument_set SET state = 'STORAGE' WHERE barcode = ?", barcode);

		refused(api.scan(api.washerLoad(washer, technician), technician, barcode), 409, "SET_NOT_READY");
	}

	@Test
	void refusesToStartAnEmptyLoad() throws Exception {
		refused(api.start(api.washerLoad(washer, technician), technician), 409, "LOAD_EMPTY");
	}

	@Test
	void refusesToStartWithAnOldVersion() throws Exception {
		String load = api.washerLoad(washer, technician, barcode);
		int version = TestApi.read(api.get(load, technician), "$.version");
		api.scan(load, technician, api.set()).andExpect(status().isOk());

		refused(api.post(load + "/start", technician, "{\"version\": %d}".formatted(version)), 409, "STALE_VERSION");
	}

	@Test
	void aStartedLoadCannotBeChangedOrStartedAgain() throws Exception {
		String load = api.startedWasherLoad(washer, technician, barcode);

		refused(api.scan(load, technician, api.set()), 409, "LOAD_NOT_OPEN");
		refused(api.delete(load + "/sets/" + barcode, technician), 409, "LOAD_NOT_OPEN");
		refused(api.start(load, technician), 409, "LOAD_NOT_OPEN");
	}

	@Test
	void aMachineHasOneStartedLoad() throws Exception {
		api.startedWasherLoad(washer, technician, barcode);
		String second = api.washerLoad(washer, technician, api.set());

		refused(api.start(second, technician), 409, "MACHINE_BUSY");
		assertThatThrownBy(() -> jdbc.update(
				"INSERT INTO washer_load (machine_id, status, started_at, version) VALUES (?, 'STARTED', now(), 0)",
				washer.id()))
			.hasMessageContaining("washer_load_one_started_per_machine");

		// Another machine is not affected.
		api.startedWasherLoad(api.washer(), technician, api.set());
	}

	@Test
	void theDatabaseRequiresAStartTimeForAStartedLoad() {
		assertThatThrownBy(() -> jdbc
			.update("INSERT INTO washer_load (machine_id, status, version) VALUES (?, 'STARTED', 0)", washer.id()))
			.hasMessageContaining("washer_load_check");
	}

	@Test
	void abortingSendsTheSetsBackAndFreesTheMachine() throws Exception {
		String load = api.startedWasherLoad(washer, technician, barcode);

		api.post(load + "/abort", technician, "{\"reason\": \"Record lost\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ABORTED"));

		api.get("/api/sets/" + barcode, technician)
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.rounds", hasSize(2)));
		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$[3].reason").value("Record lost"));
		api.startedWasherLoad(washer, technician, barcode);
	}

	@Test
	void abortNeedsAReasonAndAStartedLoad() throws Exception {
		String load = api.washerLoad(washer, technician, barcode);

		refused(api.post(load + "/abort", technician, "{\"reason\": \"Mistake\"}"), 409, "LOAD_NOT_STARTED");
		api.start(load, technician);
		refused(api.post(load + "/abort", technician, "{\"reason\": \" \"}"), 400, "BAD_REQUEST");
	}

	@Test
	void twoLoadsStartedTogetherOnOneMachine() throws Exception {
		String first = api.washerLoad(washer, technician, barcode);
		String second = api.washerLoad(washer, technician, api.set());

		assertThat(together(() -> api.start(first, technician), () -> api.start(second, technician)))
			.containsExactlyInAnyOrder(200, 409);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM washer_load WHERE machine_id = ? AND status = 'STARTED'",
				Integer.class, washer.id()))
			.isEqualTo(1);
	}

	@Test
	void oneSetScannedIntoTwoLoadsTogether() throws Exception {
		String first = api.washerLoad(washer, technician);
		String second = api.washerLoad(washer, technician);

		assertThat(together(() -> api.scan(first, technician, barcode), () -> api.scan(second, technician, barcode)))
			.containsExactlyInAnyOrder(200, 409);
	}

	// The two tests below always overlap, unlike requests that are only sent together.

	@Test
	void aScanFailsWhenTheSetWentIntoAnotherLoadMeanwhile() throws Exception {
		Long first = idOf(api.washerLoad(washer, technician));
		Long second = idOf(api.washerLoad(washer, technician));

		assertConflict(() -> service.addSet(first, barcode, technician),
				() -> service.addSet(second, barcode, technician));
	}

	@Test
	void aScanFailsWhenTheLoadWasStartedMeanwhile() throws Exception {
		String load = api.washerLoad(washer, technician, barcode);
		String late = api.set();

		assertConflict(() -> service.addSet(idOf(load), late, technician), () -> run(() -> api.start(load, technician)));

		assertThat(api.stateOf(late, technician)).isEqualTo("DECONTAMINATION");
		api.get(load, technician).andExpect(jsonPath("$.sets", hasSize(1)));
	}

	/** Runs the second change after the first one has read its data, but before it commits. */
	private void assertConflict(Runnable first, Runnable second) {
		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
			first.run();
			CompletableFuture.runAsync(second).join();
		})).isInstanceOf(OptimisticLockingFailureException.class);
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
