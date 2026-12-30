package io.github.chaiwat123431.tracker.instrumentset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static io.github.chaiwat123431.tracker.CsrfCookie.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class InstrumentSetApiTest {

	private final String barcode = "SET-" + UUID.randomUUID().toString().toUpperCase().substring(0, 30);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private InstrumentSetService service;

	@Autowired
	private InstrumentSetRepository sets;

	@Autowired
	private TestUsers testUsers;

	private LoggedInUser technician;

	private LoggedInUser supervisor;

	@BeforeEach
	void createUsers() {
		technician = testUsers.create(Role.TECHNICIAN);
		supervisor = testUsers.create(Role.SUPERVISOR);
	}

	@Test
	void registersASetInDecontaminationWithItsFirstRound() throws Exception {
		register(barcode, supervisor).andExpect(status().isCreated())
			.andExpect(header().string("Location", "/api/sets/" + barcode))
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.version").value(0))
			.andExpect(jsonPath("$.rounds", hasSize(1)));

		mockMvc.perform(get("/api/sets").with(user(technician)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].barcode", hasItem(barcode)));
		mockMvc.perform(get("/api/sets/" + barcode).with(user(technician)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Basic set"));
	}

	@Test
	void refusesABarcodeThatIsTaken() throws Exception {
		register(barcode, supervisor);

		register(barcode, supervisor).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("BARCODE_TAKEN"));
	}

	@Test
	void aTechnicianCannotRegisterASet() throws Exception {
		register(barcode, technician).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		assertThat(sets.findByBarcode(barcode)).isEmpty();
	}

	@Test
	void explainsInvalidInputWithoutAStackTrace() throws Exception {
		register("not valid", supervisor).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
			.andExpect(jsonPath("$.errors.barcode").exists())
			.andExpect(jsonPath("$.trace").doesNotExist());
		mockMvc
			.perform(post("/api/sets").with(user(supervisor))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
			.andExpect(jsonPath("$.trace").doesNotExist());
		mockMvc.perform(get("/api/sets/UNKNOWN").with(user(technician)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SET_NOT_FOUND"));
	}

	@Test
	void aReturnedSetStartsANewRoundAndIsAudited() throws Exception {
		registerInUse();

		changeState("DECONTAMINATION", 0, technician).andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.rounds", hasSize(2)));

		mockMvc.perform(get("/api/sets/" + barcode + "/history").with(user(technician)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].action").value("SET_REGISTERED"))
			.andExpect(jsonPath("$[0].user").value(supervisor.getUsername()))
			.andExpect(jsonPath("$[1].action").value("SET_STATE_CHANGED"))
			.andExpect(jsonPath("$[1].user").value(technician.getUsername()))
			.andExpect(jsonPath("$[1].before.state").value("IN_USE"))
			.andExpect(jsonPath("$[1].before.round").value(1))
			.andExpect(jsonPath("$[1].after.state").value("DECONTAMINATION"))
			.andExpect(jsonPath("$[1].after.round").value(2))
			.andExpect(jsonPath("$[1].occurredAt").exists());
	}

	@Test
	void refusesATransitionThatNeedsALoad() throws Exception {
		register(barcode, supervisor);

		changeState("WASHING", 0, supervisor).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("LOAD_REQUIRED"));
		assertThat(auditEvents()).isEqualTo(1);
	}

	@Test
	void refusesAStaleVersion() throws Exception {
		registerInUse();

		changeState("DECONTAMINATION", 7, technician).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STALE_VERSION"));
	}

	@Test
	void onlyOneOfTwoConcurrentRequestsWins() throws Exception {
		registerInUse();
		CyclicBarrier bothReady = new CyclicBarrier(2);
		Callable<Integer> request = () -> {
			bothReady.await();
			return changeState("DECONTAMINATION", 0, technician).andReturn().getResponse().getStatus();
		};

		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			List<Future<Integer>> results = threads.invokeAll(List.of(request, request));
			assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
		}

		assertThat(auditEvents()).isEqualTo(2);
		assertThat(service.details(barcode).rounds()).hasSize(2);
	}

	// The requests above may run one after the other. This one always overlaps.
	@Test
	void aChangeFailsWhenAnotherOneCommitsAfterItWasRead() throws Exception {
		registerInUse();

		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
			InstrumentSet set = sets.findByBarcode(barcode).orElseThrow();
			CompletableFuture
				.runAsync(() -> service.changeState(barcode, SetState.DECONTAMINATION, 0, null, technician))
				.join();
			set.changeState(SetState.DECONTAMINATION, Role.TECHNICIAN, null);
		})).isInstanceOf(OptimisticLockingFailureException.class);
	}

	@Test
	void aRolledBackChangeLeavesNoAuditEvent() throws Exception {
		registerInUse();

		transaction.executeWithoutResult(status -> {
			service.changeState(barcode, SetState.DECONTAMINATION, 0, null, technician);
			assertThat(auditEvents()).isEqualTo(2);
			status.setRollbackOnly();
		});

		assertThat(auditEvents()).isEqualTo(1);
		assertThat(sets.findByBarcode(barcode).orElseThrow().getState()).isEqualTo(SetState.IN_USE);
	}

	@Test
	void aChangeIsRolledBackWhenItCannotBeAudited() throws Exception {
		registerInUse();
		LoggedInUser ghost = testUsers.notInTheDatabase();

		assertThatThrownBy(() -> service.changeState(barcode, SetState.DECONTAMINATION, 0, null, ghost))
			.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(sets.findByBarcode(barcode).orElseThrow().getState()).isEqualTo(SetState.IN_USE);
	}

	private ResultActions register(String barcode, LoggedInUser user) throws Exception {
		return mockMvc.perform(post("/api/sets").with(user(user))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"barcode": "%s", "name": "Basic set"}""".formatted(barcode)));
	}

	private ResultActions changeState(String state, long version, LoggedInUser user) throws Exception {
		return mockMvc.perform(post("/api/sets/" + barcode + "/state").with(user(user))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"state": "%s", "version": %d}""".formatted(state, version)));
	}

	// Loads do not exist yet, so the API cannot bring a set this far.
	private void registerInUse() throws Exception {
		register(barcode, supervisor).andExpect(status().isCreated());
		jdbc.update("UPDATE instrument_set SET state = 'IN_USE' WHERE barcode = ?", barcode);
	}

	private int auditEvents() {
		return jdbc.queryForObject("""
				SELECT count(*) FROM audit_event
				WHERE entity_type = 'INSTRUMENT_SET'
				  AND entity_id = (SELECT id::text FROM instrument_set WHERE barcode = ?)""", Integer.class, barcode);
	}

}
