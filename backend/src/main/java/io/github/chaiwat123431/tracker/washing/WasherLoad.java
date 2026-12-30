package io.github.chaiwat123431.tracker.washing;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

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
class WasherLoad {

	// Both are assumptions, see DR-004.
	private static final Duration MAX_START_DELAY = Duration.ofMinutes(15);

	private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofSeconds(5);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String machineId;

	@Enumerated(EnumType.STRING)
	private WasherLoadStatus status;

	private Instant startedAt;

	@Version
	private long version;

	protected WasherLoad() {
	}

	WasherLoad(String machineId) {
		this.machineId = machineId;
		this.status = WasherLoadStatus.OPEN;
	}

	void requireOpen() {
		if (status != WasherLoadStatus.OPEN) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_NOT_OPEN", "The load is already " + status + ".");
		}
	}

	void start() {
		requireOpen();
		status = WasherLoadStatus.STARTED;
		startedAt = Instant.now();
	}

	void abort() {
		requireStarted();
		status = WasherLoadStatus.ABORTED;
	}

	void finish(CycleResult result) {
		requireStarted();
		status = result == CycleResult.PASS ? WasherLoadStatus.PASSED : WasherLoadStatus.FAILED;
	}

	/** Only the start counts. The simulator can run fast, so its end time may be in the future. */
	boolean matches(Instant cycleStart, Instant receivedAt) {
		// Records only have whole seconds.
		Instant earliest = startedAt.truncatedTo(ChronoUnit.SECONDS);
		return !cycleStart.isBefore(earliest) && !cycleStart.isAfter(earliest.plus(MAX_START_DELAY))
				&& !cycleStart.isAfter(receivedAt.plus(MAX_CLOCK_DIFFERENCE));
	}

	private void requireStarted() {
		if (status != WasherLoadStatus.STARTED) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_NOT_STARTED",
					"Only a started load can do this. This one is " + status + ".");
		}
	}

	Long getId() {
		return id;
	}

	String getMachineId() {
		return machineId;
	}

	WasherLoadStatus getStatus() {
		return status;
	}

	Instant getStartedAt() {
		return startedAt;
	}

	long getVersion() {
		return version;
	}

}
