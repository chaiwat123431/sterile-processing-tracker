package io.github.chaiwat123431.tracker.washing;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.TestApi.Washer;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;
import tools.jackson.databind.json.JsonMapper;

/** The JSON files are real output of the washer simulator. Tests change only what they name. */
@IntegrationTest
class CycleRecordApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private WasherLoadService loadService;

	@Autowired
	private JsonMapper jsonMapper;

	private LoggedInUser technician;

	private Washer washer;

	private String barcode;

	private String load;

	@BeforeEach
	void startALoad() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		washer = api.washer();
		barcode = api.set();
		load = api.startedWasherLoad(washer, technician, barcode);
	}

	@Test
	void aPassMovesTheSetsToInspection() throws Exception {
		send(pass()).andExpect(status().isCreated())
			.andExpect(jsonPath("$.washerLoadId").value(idOf(load)));

		api.get(load, technician)
			.andExpect(jsonPath("$.status").value("PASSED"))
			.andExpect(jsonPath("$.sets[0].state").value("INSPECTION"));
		api.get("/api/sets/" + barcode + "/history", technician)
			.andExpect(jsonPath("$", hasSize(4)))
			.andExpect(jsonPath("$[3].machine").value(washer.id()))
			.andExpect(jsonPath("$[3].user").value((Object) null))
			.andExpect(jsonPath("$[3].after.state").value("INSPECTION"));
	}

	@Test
	void aFailSendsTheSetsBackIntoANewRound() throws Exception {
		send(heaterTimeout()).andExpect(status().isCreated());

		api.get(load, technician).andExpect(jsonPath("$.status").value("FAILED"));
		api.get("/api/sets/" + barcode, technician)
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.rounds", hasSize(2)));
	}

	@Test
	void sendingTheSameRecordAgainChangesNothing() throws Exception {
		Map<String, Object> record = pass();
		send(record).andExpect(status().isCreated());
		int events = auditEvents();

		String reformatted = jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(record);
		api.sendRecord(washer.apiKey(), reformatted)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.washerLoadId").value(idOf(load)));

		assertThat(auditEvents()).isEqualTo(events);
	}

	@Test
	void theSameCycleIdWithOtherContentIsAConflict() throws Exception {
		Map<String, Object> record = pass();
		send(record);
		record.put("maxTemperatureC", 93.5);

		send(record).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CYCLE_ID_CONFLICT"));
	}

	static Stream<Arguments> refusedRecords() {
		return Stream.of(Arguments.of("schemaVersion", 2, "SCHEMA_VERSION_UNKNOWN"),
				Arguments.of("schemaVersion", null, "SCHEMA_VERSION_UNKNOWN"),
				Arguments.of("programName", "Demo", "PROGRAM_NOT_ALLOWED"),
				Arguments.of("startEpochS", null, "START_TIME_MISSING"),
				Arguments.of("startEpochS", 0, "START_TIME_MISSING"),
				Arguments.of("faultCode", "DOOR_OPENED", "RECORD_INCONSISTENT"),
				Arguments.of("result", "FAIL", "RECORD_INCONSISTENT"),
				Arguments.of("a0", 2999.99, "RECORD_INCONSISTENT"),
				Arguments.of("a0", null, "RECORD_INCONSISTENT"),
				Arguments.of("cycleId", "OTHER-1767225600-1", "RECORD_INCONSISTENT"));
	}

	@ParameterizedTest
	@MethodSource("refusedRecords")
	void refusesWhatCannotCountAsEvidence(String field, Object value, String code) throws Exception {
		Map<String, Object> record = pass();
		record.put(field, value);

		send(record).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value(code));

		assertThat(storedRecords()).isZero();
		assertThat(api.stateOf(barcode, technician)).isEqualTo("WASHING");
	}

	@Test
	void anA0OfExactly3000IsEnough() throws Exception {
		Map<String, Object> record = pass();
		record.put("a0", 3000.00);

		send(record).andExpect(status().isCreated());
	}

	@ParameterizedTest
	@CsvSource({ "cycleId,", "result,", "result,MAYBE", "startEpochS,soon" })
	void refusesARecordWithBrokenFields(String field, String value) throws Exception {
		Map<String, Object> record = pass();
		record.put(field, value);

		send(record).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
	}

	@Test
	void aKeyWorksOnlyForItsOwnMachine() throws Exception {
		api.sendRecord(api.washer().apiKey(), jsonMapper.writeValueAsString(pass()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WRONG_MACHINE"));
		assertThat(storedRecords()).isZero();
	}

	// Seconds between the start of the load and the start of the cycle.
	@ParameterizedTest
	@CsvSource({ "-1, false", "0, true", "900, true", "901, false" })
	void aRecordMatchesOnlyInsideTheTimeWindow(int seconds, boolean matches) throws Exception {
		Instant loadStart = Instant.ofEpochSecond(Instant.now().getEpochSecond() - 3600);
		// Half a second later, because records only have whole seconds.
		jdbc.update("UPDATE washer_load SET started_at = to_timestamp(?) WHERE id = ?",
				loadStart.getEpochSecond() + 0.5, idOf(load));

		send(startingAt(pass(), loadStart.plusSeconds(seconds))).andExpect(status().isCreated())
			.andExpect(jsonPath("$.washerLoadId").value(matches ? idOf(load) : null));

		assertThat(api.stateOf(barcode, technician)).isEqualTo(matches ? "INSPECTION" : "WASHING");
	}

	@Test
	void aCycleThatStartsInTheFutureDoesNotMatch() throws Exception {
		send(startingAt(pass(), Instant.now().plusSeconds(60))).andExpect(status().isCreated())
			.andExpect(jsonPath("$.washerLoadId").value((Object) null));
	}

	@Test
	void anEndTimeInTheFutureIsNormal() throws Exception {
		Map<String, Object> record = pass();
		record.put("endEpochS", Instant.now().plusSeconds(3600).getEpochSecond());

		send(record).andExpect(jsonPath("$.washerLoadId").value(idOf(load)));
	}

	@Test
	void unmatchedRecordsAreListed() throws Exception {
		Map<String, Object> matched = pass();
		send(matched);
		Map<String, Object> unmatched = startingAt(heaterTimeout(), Instant.now().minusSeconds(7200));
		send(unmatched).andExpect(status().isCreated());

		String entry = "$[?(@.cycleId == '%s')]".formatted(unmatched.get("cycleId"));
		api.get("/api/cycle-records/unmatched", technician)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].cycleId", not(hasItem(matched.get("cycleId")))))
			.andExpect(jsonPath(entry + ".machineId", hasItem(washer.id())))
			.andExpect(jsonPath(entry + ".faultCode", hasItem("HEATER_TIMEOUT")));
	}

	@Test
	void anUnmatchedRecordIsNotMatchedToALaterLoad() throws Exception {
		send(pass());
		Map<String, Object> early = startingAt(pass(), Instant.now().minusSeconds(60));
		send(early).andExpect(jsonPath("$.washerLoadId").value((Object) null));
		String nextSet = api.set();
		api.startedWasherLoad(washer, technician, nextSet);

		send(early).andExpect(status().isOk()).andExpect(jsonPath("$.washerLoadId").value((Object) null));

		assertThat(api.stateOf(nextSet, technician)).isEqualTo("WASHING");
	}

	// Reviews of unmatched records

	@Test
	void aReviewIsSavedAndWrittenToTheAuditLog() throws Exception {
		LoggedInUser supervisor = users.create(Role.SUPERVISOR);
		String cycleId = unmatchedRecord();
		String entry = "$[?(@.cycleId == '%s')].review".formatted(cycleId);
		api.get("/api/cycle-records/unmatched", technician).andExpect(jsonPath(entry, hasItem((Object) null)));

		review(cycleId, supervisor, "Test run").andExpect(status().isOk())
			.andExpect(jsonPath("$.review.reviewedBy").value(supervisor.getUsername()))
			.andExpect(jsonPath("$.review.reviewedAt").isNotEmpty())
			.andExpect(jsonPath("$.review.reason").value("Test run"));

		// The record is still listed, and the load is still waiting for its own record.
		api.get("/api/cycle-records/unmatched", technician)
			.andExpect(jsonPath(entry + ".reviewedBy", hasItem(supervisor.getUsername())))
			.andExpect(jsonPath(entry + ".reason", hasItem("Test run")));
		api.get(load, technician).andExpect(jsonPath("$.status").value("STARTED"));
		assertThat(api.stateOf(barcode, technician)).isEqualTo("WASHING");

		assertThat(jdbc.queryForMap("""
				SELECT user_id, reason, before_state ->> 'reviewed' AS before, after_state ->> 'reviewed' AS after
				FROM audit_event WHERE action = 'CYCLE_RECORD_REVIEWED' AND entity_id = ?""", cycleId))
			.isEqualTo(Map.of("user_id", supervisor.getId(), "reason", "Test run", "before", "false", "after",
					"true"));
	}

	@Test
	void onlyASupervisorCanReviewARecord() throws Exception {
		String cycleId = unmatchedRecord();

		refused(review(cycleId, technician, "Test run"), 403, "FORBIDDEN");

		assertThat(reviews(cycleId)).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"reason\": \" \"}" })
	void aReviewNeedsAReason(String body) throws Exception {
		String cycleId = unmatchedRecord();

		refused(api.post("/api/cycle-records/" + cycleId + "/review", users.create(Role.SUPERVISOR), body), 400,
				"BAD_REQUEST")
			.andExpect(jsonPath("$.errors.reason").isNotEmpty());

		assertThat(reviews(cycleId)).isZero();
	}

	@Test
	void aRecordIsReviewedOnlyOnce() throws Exception {
		LoggedInUser supervisor = users.create(Role.SUPERVISOR);
		String cycleId = unmatchedRecord();
		review(cycleId, supervisor, "First").andExpect(status().isOk());

		refused(review(cycleId, supervisor, "Second"), 409, "ALREADY_REVIEWED");

		assertThat(reviews(cycleId)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT review_reason FROM cycle_record WHERE cycle_id = ?", String.class,
				cycleId))
			.isEqualTo("First");
	}

	@Test
	void twoReviewsTogetherAreSavedOnce() throws Exception {
		LoggedInUser supervisor = users.create(Role.SUPERVISOR);
		String cycleId = unmatchedRecord();

		assertThat(together(() -> review(cycleId, supervisor, "One"), () -> review(cycleId, supervisor, "Two")))
			.containsExactlyInAnyOrder(200, 409);

		assertThat(reviews(cycleId)).isEqualTo(1);
	}

	@Test
	void onlyAnUnmatchedRecordCanBeReviewed() throws Exception {
		LoggedInUser supervisor = users.create(Role.SUPERVISOR);
		Map<String, Object> matched = pass();
		send(matched).andExpect(jsonPath("$.washerLoadId").value(idOf(load)));

		refused(review((String) matched.get("cycleId"), supervisor, "Test run"), 409, "RECORD_MATCHED");
		refused(review("UNKNOWN-1", supervisor, "Test run"), 404, "RECORD_NOT_FOUND");
	}

	@Test
	void twoIdenticalRecordsTogetherChangeTheSetsOnce() throws Exception {
		Map<String, Object> record = heaterTimeout();

		assertThat(together(() -> send(record), () -> send(record))).containsExactlyInAnyOrder(201, 200);

		api.get("/api/sets/" + barcode, technician).andExpect(jsonPath("$.rounds", hasSize(2)));
		assertThat(storedRecords()).isEqualTo(1);
		assertThat(auditEvents()).isEqualTo(3);
	}

	@Test
	void twoDifferentRecordsTogetherFinishTheLoadOnce() throws Exception {
		Map<String, Object> first = pass();
		Map<String, Object> second = pass();
		second.put("cycleId", first.get("cycleId") + "0");

		assertThat(together(() -> send(first), () -> send(second))).containsExactly(201, 201);

		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM cycle_record WHERE machine_id = ? AND washer_load_id IS NULL", Integer.class,
				washer.id()))
			.isEqualTo(1);
	}

	@Test
	void aRecordWaitsForAnAbortAndIsThenUnmatched() throws Exception {
		Map<String, Object> record = pass();

		CompletableFuture<Integer> answer = transaction.execute(status -> {
			loadService.abort(Long.valueOf(idOf(load)), "Record lost", technician);
			CompletableFuture<Integer> sent = CompletableFuture.supplyAsync(() -> statusOf(record));
			waitUntilTheRecordIsBlocked();
			return sent;
		});

		assertThat(answer.join()).isEqualTo(201);
		assertThat(jdbc.queryForObject("SELECT washer_load_id FROM cycle_record WHERE cycle_id = ?", Long.class,
				record.get("cycleId")))
			.isNull();
		assertThat(api.stateOf(barcode, technician)).isEqualTo("DECONTAMINATION");
	}

	/** Too old for the started load. */
	private String unmatchedRecord() throws Exception {
		Map<String, Object> record = startingAt(heaterTimeout(), Instant.now().minusSeconds(7200));
		send(record).andExpect(status().isCreated()).andExpect(jsonPath("$.washerLoadId").value((Object) null));
		return (String) record.get("cycleId");
	}

	private ResultActions review(String cycleId, LoggedInUser user, String reason) throws Exception {
		return api.post("/api/cycle-records/" + cycleId + "/review", user, """
				{"reason": "%s"}""".formatted(reason));
	}

	private int reviews(String cycleId) {
		return jdbc.queryForObject(
				"SELECT count(*) FROM audit_event WHERE action = 'CYCLE_RECORD_REVIEWED' AND entity_id = ?",
				Integer.class, cycleId);
	}

	private static ResultActions refused(ResultActions result, int status, String code) throws Exception {
		return result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
	}

	private void waitUntilTheRecordIsBlocked() {
		Instant deadline = Instant.now().plusSeconds(10);
		while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'",
				Integer.class) == 0) {
			assertThat(Instant.now()).as("the record should wait for the abort").isBefore(deadline);
			Thread.onSpinWait();
		}
	}

	private int statusOf(Map<String, Object> record) {
		try {
			return send(record).andReturn().getResponse().getStatus();
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private ResultActions send(Map<String, Object> record) throws Exception {
		return api.sendRecord(washer.apiKey(), jsonMapper.writeValueAsString(record));
	}

	private Map<String, Object> pass() throws IOException {
		return startingAt(fixture("pass.json"), Instant.now());
	}

	private Map<String, Object> heaterTimeout() throws IOException {
		return startingAt(fixture("heater-timeout.json"), Instant.now());
	}

	private Map<String, Object> fixture(String file) throws IOException {
		try (InputStream json = getClass().getResourceAsStream("/cycle-records/" + file)) {
			Map<String, Object> record = new HashMap<>();
			jsonMapper.readValue(json, Map.class).forEach((key, value) -> record.put((String) key, value));
			record.put("machineId", washer.id());
			return record;
		}
	}

	private Map<String, Object> startingAt(Map<String, Object> record, Instant start) {
		record.put("startEpochS", start.getEpochSecond());
		record.put("cycleId", washer.id() + "-" + start.getEpochSecond() + "-1");
		return record;
	}

	private int storedRecords() {
		return jdbc.queryForObject("SELECT count(*) FROM cycle_record WHERE machine_id = ?", Integer.class,
				washer.id());
	}

	private int auditEvents() {
		return jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE machine_id = ?", Integer.class,
				washer.id());
	}

	private static Integer idOf(String loadPath) {
		return Integer.valueOf(loadPath.substring(loadPath.lastIndexOf('/') + 1));
	}

}
