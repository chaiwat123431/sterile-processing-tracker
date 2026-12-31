package io.github.chaiwat123431.tracker.washing;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Plays the part of one washer, so the demo works without a real one. Its records are
 * checked and matched like all others. See DR-027.
 */
@Component
@Profile("demo")
@EnableScheduling
class DemoWasher {

	private static final Duration CYCLE_TIME = Duration.ofSeconds(5);

	private final String machineId;

	private final WasherLoadRepository loads;

	private final CycleRecordService records;

	DemoWasher(@Value("${demo.washer}") String machineId, WasherLoadRepository loads, CycleRecordService records) {
		this.machineId = machineId;
		this.loads = loads;
		this.records = records;
	}

	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.SECONDS)
	void finishStartedLoad() {
		loads.findByMachineIdAndStatus(machineId, WasherLoadStatus.STARTED)
			.filter(load -> load.getStartedAt().plus(CYCLE_TIME).isBefore(Instant.now()))
			.ifPresent(load -> records.receive(machineId, passRecord(load)));
	}

	private Map<String, Object> passRecord(WasherLoad load) {
		long start = load.getStartedAt().getEpochSecond();
		Map<String, Object> record = new HashMap<>();
		record.put("schemaVersion", 1);
		record.put("cycleId", machineId + "-" + start + "-" + load.getId());
		record.put("machineId", machineId);
		record.put("programName", "Standard");
		record.put("startEpochS", start);
		record.put("a0", 4000.0);
		record.put("result", "PASS");
		record.put("faultCode", null);
		return record;
	}

}
