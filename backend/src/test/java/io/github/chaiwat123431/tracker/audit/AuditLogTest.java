package io.github.chaiwat123431.tracker.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.chaiwat123431.tracker.IntegrationTest;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

@IntegrationTest
class AuditLogTest {

	@Autowired
	private AuditLog auditLog;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private TestUsers testUsers;

	@ParameterizedTest
	@ValueSource(strings = { "UPDATE audit_event SET reason = 'changed'", "DELETE FROM audit_event",
			"TRUNCATE audit_event" })
	void theDatabaseRefusesToChangeEvents(String statement) {
		LoggedInUser user = testUsers.create(Role.TECHNICIAN);
		transaction.executeWithoutResult(status -> record(user));

		assertThatThrownBy(() -> jdbc.execute(statement)).hasMessageContaining("append-only");

		assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_event WHERE user_id = ? AND reason IS NULL",
				Integer.class, user.getId()))
			.isEqualTo(1);
	}

	@Test
	void anEventHasExactlyOneActor() {
		LoggedInUser user = testUsers.create(Role.TECHNICIAN);
		jdbc.update("INSERT INTO machine VALUES ('WD-ACTOR', 'WASHER', 'unused') ON CONFLICT DO NOTHING");

		insertWithActor(user.getId(), null);
		insertWithActor(null, "WD-ACTOR");
		assertThatThrownBy(() -> insertWithActor(null, null)).hasMessageContaining("audit_event_one_actor");
		assertThatThrownBy(() -> insertWithActor(user.getId(), "WD-ACTOR"))
			.hasMessageContaining("audit_event_one_actor");
	}

	private void insertWithActor(Long userId, String machineId) {
		jdbc.update("""
				INSERT INTO audit_event (user_id, machine_id, action, entity_type, entity_id, after_state, occurred_at)
				VALUES (?, ?, 'SET_REGISTERED', 'TEST', '1', '{}', now())""", userId, machineId);
	}

	@Test
	void anEventCannotBeWrittenOutsideATransaction() {
		LoggedInUser user = testUsers.create(Role.TECHNICIAN);

		assertThatThrownBy(() -> record(user)).isInstanceOf(IllegalTransactionStateException.class);
	}

	private void record(LoggedInUser user) {
		auditLog.record(Actor.user(user), AuditAction.SET_REGISTERED, "TEST", "1", null, Map.of("state", "DECONTAMINATION"), null);
	}

}
