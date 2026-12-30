package io.github.chaiwat123431.tracker.sterilizing;

import java.time.Instant;

import org.springframework.http.HttpStatus;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
class SterilizerLoad {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String machineId;

	@Enumerated(EnumType.STRING)
	private SterilizerLoadStatus status;

	/** Null until the cycle has passed. */
	@Enumerated(EnumType.STRING)
	private IndicatorResult indicatorResult;

	private Instant startedAt;

	private Instant recalledAt;

	private String recallReason;

	@Version
	private long version;

	protected SterilizerLoad() {
	}

	SterilizerLoad(String machineId) {
		this.machineId = machineId;
		this.status = SterilizerLoadStatus.OPEN;
	}

	void requireOpen() {
		if (status != SterilizerLoadStatus.OPEN) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_NOT_OPEN", "The load is already " + status + ".");
		}
	}

	void start() {
		requireOpen();
		status = SterilizerLoadStatus.STARTED;
		startedAt = Instant.now();
	}

	void finish(CycleResult result) {
		if (status != SterilizerLoadStatus.STARTED) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_NOT_STARTED",
					"Only a started load can do this. This one is " + status + ".");
		}
		if (result == CycleResult.PASS) {
			status = SterilizerLoadStatus.PASSED;
			indicatorResult = IndicatorResult.PENDING;
		}
		else {
			status = SterilizerLoadStatus.FAILED;
		}
	}

	/** PENDING to PASS or FAIL, and PASS to FAIL. A FAIL is final. */
	void recordIndicator(IndicatorResult result) {
		requirePassedCycle();
		boolean allowed = switch (indicatorResult) {
			case PENDING -> result != IndicatorResult.PENDING;
			case PASS -> result == IndicatorResult.FAIL;
			case FAIL -> false;
		};
		if (!allowed) {
			throw new ApiException(HttpStatus.CONFLICT, "INDICATOR_CHANGE_NOT_ALLOWED",
					"The indicator result cannot change from " + indicatorResult + " to " + result + ".");
		}
		indicatorResult = result;
	}

	void recall(String reason) {
		requirePassedCycle();
		if (isRecalled()) {
			throw new ApiException(HttpStatus.CONFLICT, "ALREADY_RECALLED", "This load was already recalled.");
		}
		recalledAt = Instant.now();
		recallReason = reason;
	}

	boolean isRecalled() {
		return recalledAt != null;
	}

	private void requirePassedCycle() {
		if (status != SterilizerLoadStatus.PASSED) {
			throw new ApiException(HttpStatus.CONFLICT, "CYCLE_NOT_PASSED",
					"This needs a load with a passed cycle. This one is " + status + ".");
		}
	}

	Long getId() {
		return id;
	}

	String getMachineId() {
		return machineId;
	}

	SterilizerLoadStatus getStatus() {
		return status;
	}

	IndicatorResult getIndicatorResult() {
		return indicatorResult;
	}

	Instant getStartedAt() {
		return startedAt;
	}

	Instant getRecalledAt() {
		return recalledAt;
	}

	String getRecallReason() {
		return recallReason;
	}

	long getVersion() {
		return version;
	}

}
