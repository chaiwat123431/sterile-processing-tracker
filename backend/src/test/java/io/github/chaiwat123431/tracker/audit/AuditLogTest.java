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
	void anEventCannotBeWrittenOutsideATransaction() {
		LoggedInUser user = testUsers.create(Role.TECHNICIAN);

		assertThatThrownBy(() -> record(user)).isInstanceOf(IllegalTransactionStateException.class);
	}

	private void record(LoggedInUser user) {
		auditLog.record(user, AuditAction.SET_REGISTERED, "TEST", 1L, null, Map.of("state", "DECONTAMINATION"), null);
	}

}
