package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import io.github.chaiwat123431.tracker.machine.CycleResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** Inserted with CycleRecordRepository.insertIfNew, so there is no public constructor. */
@Entity
class CycleRecord {

	@Id
	private String cycleId;

	private String machineId;

	private Long washerLoadId;

	private Instant cycleStartedAt;

	@Enumerated(EnumType.STRING)
	private CycleResult result;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(updatable = false)
	private Map<String, Object> content;

	private Instant receivedAt;

	protected CycleRecord() {
	}

	void matchTo(WasherLoad load) {
		washerLoadId = load.getId();
	}

	String getCycleId() {
		return cycleId;
	}

	String getMachineId() {
		return machineId;
	}

	Long getWasherLoadId() {
		return washerLoadId;
	}

	Instant getCycleStartedAt() {
		return cycleStartedAt;
	}

	CycleResult getResult() {
		return result;
	}

	Object getFaultCode() {
		return content.get("faultCode");
	}

	Instant getReceivedAt() {
		return receivedAt;
	}

}
