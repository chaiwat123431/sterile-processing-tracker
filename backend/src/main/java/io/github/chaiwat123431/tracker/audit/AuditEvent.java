package io.github.chaiwat123431.tracker.audit;

import java.time.Instant;
import java.util.Map;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import io.github.chaiwat123431.tracker.user.AppUser;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

// Without @Immutable Hibernate may see the JSON values as changed and send an UPDATE.
@Entity
@Immutable
public class AuditEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	private AppUser user;

	private String machineId;

	@Enumerated(EnumType.STRING)
	private AuditAction action;

	private String entityType;

	private String entityId;

	@JdbcTypeCode(SqlTypes.JSON)
	private Map<String, Object> beforeState;

	@JdbcTypeCode(SqlTypes.JSON)
	private Map<String, Object> afterState;

	private String reason;

	private Instant occurredAt;

	protected AuditEvent() {
	}

	AuditEvent(AppUser user, String machineId, AuditAction action, String entityType, String entityId,
			Map<String, Object> beforeState, Map<String, Object> afterState, String reason) {
		this.user = user;
		this.machineId = machineId;
		this.action = action;
		this.entityType = entityType;
		this.entityId = entityId;
		this.beforeState = beforeState;
		this.afterState = afterState;
		this.reason = reason;
		this.occurredAt = Instant.now();
	}

	/** Null when a machine caused the event. */
	public String getUsername() {
		return user == null ? null : user.getUsername();
	}

	/** Null when a user caused the event. */
	public String getMachineId() {
		return machineId;
	}

	public AuditAction getAction() {
		return action;
	}

	public Map<String, Object> getBeforeState() {
		return beforeState;
	}

	public Map<String, Object> getAfterState() {
		return afterState;
	}

	public String getReason() {
		return reason;
	}

	public Instant getOccurredAt() {
		return occurredAt;
	}

}
