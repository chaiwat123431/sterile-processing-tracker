package io.github.chaiwat123431.tracker.sterilizing;

import static io.github.chaiwat123431.tracker.TestApi.together;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.TestApi;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class RecallApiTest {

	@Autowired
	private TestApi api;

	@Autowired
	private TestUsers users;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private RecallService recallService;

	@Autowired
	private IssueService issueService;

	private LoggedInUser technician;

	private LoggedInUser supervisor;

	private String sterilizer;

	private String barcode;

	private String load;

	@BeforeEach
	void storeASet() throws Exception {
		technician = users.create(Role.TECHNICIAN);
		supervisor = users.create(Role.SUPERVISOR);
		sterilizer = api.sterilizer();
		barcode = api.inspectedSet(technician);
		load = api.storedLoad(sterilizer, technician, barcode);
	}

	@AfterEach
	void logOut() {
		SecurityContextHolder.clearContext();
	}

	// Indicator results

	@ParameterizedTest
	@CsvSource({ "PENDING, PASS, true", "PENDING, FAIL, true", "PENDING, PENDING, false", "PASS, FAIL, true",
			"PASS, PASS, false", "PASS, PENDING, false", "FAIL, PASS, false", "FAIL, FAIL, false",
			"FAIL, PENDING, false" })
	void anIndicatorChangesOnlyInTheAllowedWays(String from, String to, boolean allowed) throws Exception {
		if (!from.equals("PENDING")) {
			api.indicator(load, supervisor, from).andExpect(status().isOk());
		}

		ResultActions result = api.indicator(load, supervisor, to);

		if (allowed) {
			result.andExpect(status().isOk()).andExpect(jsonPath("$.indicatorResult").value(to));
		}
		else {
			refused(result, 409, "INDICATOR_CHANGE_NOT_ALLOWED");
		}
		boolean recalled = from.equals("FAIL") || allowed && to.equals("FAIL");
		assertThat(api.stateOf(barcode, technician)).isEqualTo(recalled ? "QUARANTINE" : "STORAGE");
		assertThat(auditEvents("LOAD_RECALLED")).isEqualTo(recalled ? 1 : 0);
	}

	@Test
	void indicatorAndRecallNeedAPassedCycle() throws Exception {
		String other = api.sterilizerLoad(sterilizer, technician, api.inspectedSet(technician));
		refused(api.indicator(other, supervisor, "PASS"), 409, "CYCLE_NOT_PASSED");
		refused(recall(other, supervisor), 409, "CYCLE_NOT_PASSED");

		api.start(other, technician);
		refused(api.indicator(other, supervisor, "FAIL"), 409, "CYCLE_NOT_PASSED");
		refused(recall(other, supervisor), 409, "CYCLE_NOT_PASSED");

		api.cycleResult(other, technician, "FAIL");
		refused(api.indicator(other, supervisor, "FAIL"), 409, "CYCLE_NOT_PASSED");
		refused(recall(other, supervisor), 409, "CYCLE_NOT_PASSED");
	}

	@Test
	void aTechnicianCanOnlyReadTheReport() throws Exception {
		refused(api.indicator(load, technician, "PASS"), 403, "FORBIDDEN");
		refused(api.indicator(load, technician, "FAIL"), 403, "FORBIDDEN");
		refused(recall(load, technician), 403, "FORBIDDEN");
		assertThat(api.stateOf(barcode, technician)).isEqualTo("STORAGE");

		recall(load, supervisor).andExpect(status().isOk());
		report(load).andExpect(status().isOk());
	}

	@Test
	void refusesInvalidRequests() throws Exception {
		refused(api.post(load + "/recall", supervisor, "{\"reason\": \" \"}"), 400, "BAD_REQUEST");
		refused(api.post(load + "/recall", supervisor, "{}"), 400, "BAD_REQUEST");
		refused(api.indicator(load, supervisor, "MAYBE"), 400, "BAD_REQUEST");
		refused(api.indicator("/api/sterilizer-loads/0", supervisor, "PASS"), 404, "LOAD_NOT_FOUND");
		refused(recall("/api/sterilizer-loads/0", supervisor), 404, "LOAD_NOT_FOUND");
		refused(report("/api/sterilizer-loads/0"), 404, "LOAD_NOT_FOUND");
		refused(report(load), 404, "NOT_RECALLED");
	}

	// Recall

	@Test
	void aLoadIsRecalledOnlyOnce() throws Exception {
		recall(load, supervisor).andExpect(status().isOk()).andExpect(jsonPath("$.reason").value("Wrong cycle"));
		refused(recall(load, supervisor), 409, "ALREADY_RECALLED");

		api.indicator(load, supervisor, "FAIL")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.indicatorResult").value("FAIL"));

		report(load).andExpect(jsonPath("$.reason").value("Wrong cycle")).andExpect(jsonPath("$.sets", hasSize(1)));
		assertThat(auditEvents("LOAD_RECALLED")).isEqualTo(1);
	}

	@Test
	void aPassedIndicatorDoesNotCancelARecall() throws Exception {
		recall(load, supervisor);

		api.indicator(load, supervisor, "PASS").andExpect(status().isOk());

		report(load).andExpect(status().isOk()).andExpect(jsonPath("$.indicatorResult").value("PASS"));
		assertThat(api.stateOf(barcode, technician)).isEqualTo("QUARANTINE");
		refused(api.issue(barcode, technician, "CASE-0001"), 409, "LOAD_RECALLED");
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void everyCategoryIsReportedMostUrgentFirst(boolean byIndicator) throws Exception {
		String inUse = api.inspectedSet(technician);
		String usedAndReturned = api.inspectedSet(technician);
		String returnedUnused = api.inspectedSet(technician);
		String shared = api.storedLoad(sterilizer, technician, returnedUnused, barcodeInNewRound(), usedAndReturned,
				inUse);
		api.issue(inUse, technician, "CASE-0001").andExpect(status().isOk());
		api.issue(usedAndReturned, technician, "CASE-0002").andExpect(status().isOk());
		api.returnSet(usedAndReturned, technician).andExpect(status().isOk());
		api.returnSet(returnedUnused, technician).andExpect(status().isOk());

		(byIndicator ? api.indicator(shared, supervisor, "FAIL") : recall(shared, supervisor))
			.andExpect(status().isOk());

		report(shared).andExpect(status().isOk())
			.andExpect(jsonPath("$.counts.inUse").value(1))
			.andExpect(jsonPath("$.counts.usedAndReturned").value(1))
			.andExpect(jsonPath("$.counts.quarantined").value(1))
			.andExpect(jsonPath("$.counts.returnedUnused").value(1))
			.andExpect(jsonPath("$.sets[*].barcode", contains(inUse, usedAndReturned, barcode, returnedUnused)))
			.andExpect(jsonPath("$.sets[*].category",
					contains("IN_USE", "USED_AND_RETURNED", "QUARANTINED", "RETURNED_UNUSED")))
			.andExpect(jsonPath("$.sets[*].atRecall.state",
					contains("IN_USE", "DECONTAMINATION", "STORAGE", "DECONTAMINATION")))
			.andExpect(jsonPath("$.sets[*].now.state",
					contains("IN_USE", "DECONTAMINATION", "QUARANTINE", "DECONTAMINATION")))
			.andExpect(jsonPath("$.sets[*].caseReference", contains("CASE-0001", "CASE-0002", null, null)))
			.andExpect(jsonPath("$.sets[0].usedAt").isNotEmpty())
			.andExpect(jsonPath("$.sets[2].usedAt").isEmpty());
		assertThat(actions(inUse)).endsWith("SET_ISSUED", "SET_RECALLED");
		assertThat(actions(barcode)).endsWith("SET_RECALLED", "SET_STATE_CHANGED");
	}

	@Test
	void aSetInALaterRoundIsReportedButNotMoved() throws Exception {
		api.issue(barcode, technician, "CASE-0001").andExpect(status().isOk());
		api.returnSet(barcode, technician).andExpect(status().isOk());
		api.washAndInspect(barcode, technician);
		String later = api.storedLoad(sterilizer, technician, barcode);

		api.indicator(load, supervisor, "FAIL").andExpect(status().isOk());

		assertThat(api.stateOf(barcode, technician)).isEqualTo("STORAGE");
		report(load).andExpect(jsonPath("$.sets[0].category").value("USED_AND_RETURNED"))
			.andExpect(jsonPath("$.sets[0].affectedRound").value(1))
			.andExpect(jsonPath("$.sets[0].atRecall.state").value("STORAGE"))
			.andExpect(jsonPath("$.sets[0].atRecall.round").value(2))
			.andExpect(jsonPath("$.sets[0].caseReference").value("CASE-0001"));

		// In use again, but in another case. This recall is not about that use.
		api.issue(barcode, technician, "CASE-0002").andExpect(status().isOk());
		report(load).andExpect(jsonPath("$.counts.inUse").value(0))
			.andExpect(jsonPath("$.sets[0].now.state").value("IN_USE"))
			.andExpect(jsonPath("$.sets[0].caseReference").value("CASE-0001"));

		recall(later, supervisor).andExpect(jsonPath("$.sets[0].category").value("IN_USE"))
			.andExpect(jsonPath("$.sets[0].caseReference").value("CASE-0002"));
	}

	@Test
	void thePositionAtRecallNeverChanges() throws Exception {
		api.issue(barcode, technician, "CASE-0001").andExpect(status().isOk());
		api.indicator(load, supervisor, "FAIL").andExpect(status().isOk());
		api.returnSet(barcode, technician).andExpect(status().isOk());

		report(load).andExpect(jsonPath("$.sets[0].atRecall.state").value("IN_USE"))
			.andExpect(jsonPath("$.sets[0].now.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.sets[0].now.round").value(2))
			.andExpect(jsonPath("$.counts.inUse").value(0))
			.andExpect(jsonPath("$.counts.usedAndReturned").value(1));
		for (String statement : List.of("UPDATE recalled_set SET state_at_recall = 'STORAGE'",
				"DELETE FROM recalled_set", "TRUNCATE recalled_set")) {
			assertThatThrownBy(() -> jdbc.execute(statement)).hasMessageContaining("never changes");
		}
	}

	@Test
	void aSetReleasedFromQuarantineStaysInTheReport() throws Exception {
		api.indicator(load, supervisor, "FAIL");
		refused(api.returnSet(barcode, technician), 403, "FORBIDDEN");
		api.returnSet(barcode, supervisor).andExpect(status().isOk());

		report(load).andExpect(jsonPath("$.counts.quarantined").value(1))
			.andExpect(jsonPath("$.sets[0].now.state").value("DECONTAMINATION"));
	}

	@Test
	void theDatabaseRefusesAFailWithoutARecall() {
		assertThatThrownBy(
				() -> jdbc.update("UPDATE sterilizer_load SET indicator_result = 'FAIL' WHERE id = ?", idOf(load)))
			.hasMessageContaining("sterilizer_load_fail_is_recalled");
		assertThatThrownBy(() -> jdbc.update("UPDATE sterilizer_load SET recalled_at = now() WHERE id = ?", idOf(load)))
			.hasMessageContaining("sterilizer_load_recall_complete");
	}

	@Test
	void aRecallThatFailsHalfwayChangesNothing() throws Exception {
		String second = api.inspectedSet(technician);
		String shared = api.storedLoad(sterilizer, technician, barcodeInNewRound(), second);
		// Makes the second set fail, after the first one was already moved.
		jdbc.update("""
				INSERT INTO recalled_set (round_id, state_at_recall, round_at_recall)
				SELECT id, 'STORAGE', 1 FROM reprocessing_round
				WHERE set_id = (SELECT id FROM instrument_set WHERE barcode = ?)""", second);
		int events = allAuditEvents();

		refused(api.indicator(shared, supervisor, "FAIL"), 500, "INTERNAL_ERROR");

		api.get(shared, technician)
			.andExpect(jsonPath("$.indicatorResult").value("PENDING"))
			.andExpect(jsonPath("$.recalledAt").isEmpty());
		assertThat(api.stateOf(barcode, technician)).isEqualTo("STORAGE");
		assertThat(allAuditEvents()).isEqualTo(events);
	}

	// Loads to review

	@Test
	void listsOtherLoadsUpToThePassedIndicatorsAroundIt() throws Exception {
		// The load from the setup is before the passed one, so it must not be listed.
		String passedBefore = newLoad(sterilizer);
		String pendingBefore = newLoad(sterilizer);
		String recalled = newLoad(sterilizer);
		String failedCycle = api.sterilizerLoad(sterilizer, technician, api.inspectedSet(technician));
		api.start(failedCycle, technician);
		api.cycleResult(failedCycle, technician, "FAIL");
		String pendingAfter = newLoad(sterilizer);
		newLoad(api.sterilizer());
		String running = api.sterilizerLoad(sterilizer, technician, api.inspectedSet(technician));
		api.start(running, technician);
		api.indicator(passedBefore, supervisor, "PASS");

		api.indicator(recalled, supervisor, "FAIL").andExpect(status().isOk());

		report(recalled).andExpect(
				jsonPath("$.loadsToReview[*].id", contains(id(pendingBefore), id(pendingAfter), id(running))));
		api.get(pendingBefore, technician).andExpect(jsonPath("$.sets[0].state").value("STORAGE"));

		// A later passed indicator ends the range.
		api.indicator(pendingAfter, supervisor, "PASS");
		report(recalled).andExpect(jsonPath("$.loadsToReview[*].id", contains(id(pendingBefore))));
	}

	// Races

	@RepeatedTest(15)
	void aSetIssuedDuringARecallIsQuarantinedOrReportedInUse() throws Exception {
		List<Integer> results = together(() -> api.issue(barcode, technician, "CASE-0001"),
				() -> api.indicator(load, supervisor, "FAIL"));

		assertThat(results.get(1)).isEqualTo(200);
		boolean issued = results.get(0) == 200;
		assertThat(results.get(0)).isIn(200, 409);
		assertThat(api.stateOf(barcode, technician)).isEqualTo(issued ? "IN_USE" : "QUARANTINE");
		report(load).andExpect(jsonPath("$.sets[0].category").value(issued ? "IN_USE" : "QUARANTINED"))
			.andExpect(jsonPath("$.sets[0].caseReference").value(issued ? "CASE-0001" : null));
	}

	// The next two force each order, because the test above may always see the same one.

	@Test
	void aRecallWaitsForAnIssueThatCameFirst() throws Exception {
		int version = api.versionOf(barcode, technician);

		CompletableFuture<Integer> recall = transaction.execute(status -> {
			issueService.issue(barcode, "CASE-0001", version, technician);
			CompletableFuture<Integer> sent = send(() -> api.indicator(load, supervisor, "FAIL"));
			waitUntilARequestIsBlocked();
			return sent;
		});

		assertThat(recall.join()).isEqualTo(200);
		report(load).andExpect(jsonPath("$.sets[0].category").value("IN_USE"))
			.andExpect(jsonPath("$.sets[0].atRecall.state").value("IN_USE"))
			.andExpect(jsonPath("$.sets[0].caseReference").value("CASE-0001"));
	}

	@Test
	void anIssueThatComesDuringARecallIsRefused() throws Exception {
		logInForServiceCalls(supervisor);

		CompletableFuture<Integer> issue = transaction.execute(status -> {
			recallService.recallByHand(idOf(load), "Wrong cycle", supervisor);
			CompletableFuture<Integer> sent = send(() -> api.issue(barcode, technician, "CASE-0001"));
			waitUntilARequestIsBlocked();
			return sent;
		});

		assertThat(issue.join()).isEqualTo(409);
		assertThat(api.stateOf(barcode, technician)).isEqualTo("QUARANTINE");
		report(load).andExpect(jsonPath("$.sets[0].category").value("QUARANTINED"))
			.andExpect(jsonPath("$.sets[0].caseReference").isEmpty());
	}

	@RepeatedTest(5)
	void aSetReturnedDuringARecallDoesNotStopTheRecall() throws Exception {
		List<Integer> results = together(() -> api.returnSet(barcode, technician),
				() -> api.indicator(load, supervisor, "FAIL"));

		assertThat(results.get(1)).isEqualTo(200);
		// After the recall the set is in quarantine, where a technician is refused with 403.
		boolean returned = results.get(0) == 200;
		assertThat(results.get(0)).isIn(200, 403, 409);
		report(load)
			.andExpect(jsonPath("$.sets[0].category").value(returned ? "RETURNED_UNUSED" : "QUARANTINED"));
	}

	@Test
	void twoRecallsTogether() throws Exception {
		assertThat(together(() -> recall(load, supervisor), () -> recall(load, supervisor)))
			.containsExactlyInAnyOrder(200, 409);

		assertThat(auditEvents("LOAD_RECALLED")).isEqualTo(1);
		report(load).andExpect(jsonPath("$.sets", hasSize(1)));
	}

	@RepeatedTest(5)
	void aFailedIndicatorAndAManualRecallTogether() throws Exception {
		List<Integer> results = together(() -> api.indicator(load, supervisor, "FAIL"),
				() -> recall(load, supervisor));

		assertThat(results.get(0)).isEqualTo(200);
		assertThat(results.get(1)).isIn(200, 409);
		assertThat(auditEvents("LOAD_RECALLED")).isEqualTo(1);
	}

	/** Takes the set through a new round, so that it can go into another load. */
	private String barcodeInNewRound() throws Exception {
		api.returnSet(barcode, technician).andExpect(status().isOk());
		api.washAndInspect(barcode, technician);
		return barcode;
	}

	private String newLoad(String machineId) throws Exception {
		return api.storedLoad(machineId, technician, api.inspectedSet(technician));
	}

	private ResultActions recall(String loadPath, LoggedInUser user) throws Exception {
		return api.post(loadPath + "/recall", user, "{\"reason\": \"Wrong cycle\"}");
	}

	private ResultActions report(String loadPath) throws Exception {
		return api.get(loadPath + "/recall", technician);
	}

	private List<String> actions(String barcode) throws Exception {
		return TestApi.read(api.get("/api/sets/" + barcode + "/history", technician), "$[*].action");
	}

	private int auditEvents(String action) {
		return jdbc.queryForObject("""
				SELECT count(*) FROM audit_event
				WHERE entity_type = 'STERILIZER_LOAD' AND entity_id = ? AND action = ?""", Integer.class,
				idOf(load).toString(), action);
	}

	private int allAuditEvents() {
		return jdbc.queryForObject("SELECT count(*) FROM audit_event", Integer.class);
	}

	private static CompletableFuture<Integer> send(Callable<ResultActions> request) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return request.call().andReturn().getResponse().getStatus();
			}
			catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
	}

	private void waitUntilARequestIsBlocked() {
		Instant deadline = Instant.now().plusSeconds(10);
		while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'",
				Integer.class) == 0) {
			assertThat(Instant.now()).as("the other request should wait").isBefore(deadline);
			Thread.onSpinWait();
		}
	}

	private static void logInForServiceCalls(LoggedInUser user) {
		SecurityContextHolder.getContext()
			.setAuthentication(new TestingAuthenticationToken(user, null, List.copyOf(user.getAuthorities())));
	}

	private static Long idOf(String loadPath) {
		return Long.valueOf(loadPath.substring(loadPath.lastIndexOf('/') + 1));
	}

	private static Integer id(String loadPath) {
		return idOf(loadPath).intValue();
	}

	private static void refused(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
	}

}
