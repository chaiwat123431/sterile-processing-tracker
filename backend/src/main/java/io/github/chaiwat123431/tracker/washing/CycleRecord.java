package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.http.HttpStatus;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import io.github.chaiwat123431.tracker.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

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

	private Instant reviewedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	private AppUser reviewedBy;

	private String reviewReason;

	protected CycleRecord() {
	}

	void matchTo(WasherLoad load) {
		washerLoadId = load.getId();
	}

	/** Only says that someone looked at the record. It proves nothing about a load. */
	void review(AppUser user, String reason) {
		if (washerLoadId != null) {
			throw new ApiException(HttpStatus.CONFLICT, "RECORD_MATCHED",
					"This record belongs to a washer load, so it needs no review.");
		}
		if (isReviewed()) {
			throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REVIEWED", "This record was already reviewed.");
		}
		reviewedAt = Instant.now();
		reviewedBy = user;
		reviewReason = reason;
	}

	boolean isReviewed() {
		return reviewedAt != null;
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

	Instant getReviewedAt() {
		return reviewedAt;
	}

	AppUser getReviewedBy() {
		return reviewedBy;
	}

	String getReviewReason() {
		return reviewReason;
	}

}
