package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import tools.jackson.databind.json.JsonMapper;

@Service
class CycleRecordService {

	private final CycleRecordRepository records;

	private final WasherLoadRepository loads;

	private final WasherLoadService loadService;

	private final AuditLog auditLog;

	private final JsonMapper jsonMapper;

	CycleRecordService(CycleRecordRepository records, WasherLoadRepository loads, WasherLoadService loadService,
			AuditLog auditLog, JsonMapper jsonMapper) {
		this.records = records;
		this.loads = loads;
		this.loadService = loadService;
		this.auditLog = auditLog;
		this.jsonMapper = jsonMapper;
	}

	@Transactional
	Receipt receive(String machineId, Map<String, Object> json) {
		CycleRecordContent content = CycleRecordContent.read(json, jsonMapper);
		if (!content.machineId().equals(machineId)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "WRONG_MACHINE", "This API key belongs to another machine.");
		}

		String text = jsonMapper.writeValueAsString(json);
		Instant receivedAt = Instant.now();
		// Inserting first claims the cycleId: of two equal requests only one goes on.
		boolean isNew = records.insertIfNew(content.cycleId(), machineId, content.cycleStart(),
				content.result().name(), text, receivedAt) == 1;
		if (!isNew && !records.hasContent(content.cycleId(), text)) {
			throw new ApiException(HttpStatus.CONFLICT, "CYCLE_ID_CONFLICT",
					"This cycleId was already received with different content.");
		}

		CycleRecord record = records.findById(content.cycleId()).orElseThrow();
		if (isNew) {
			process(record);
		}
		return new Receipt(record, isNew);
	}

	@Transactional(readOnly = true)
	List<CycleRecord> unmatched() {
		return records.findByWasherLoadIdIsNullOrderByReceivedAtDesc();
	}

	private void process(CycleRecord record) {
		Actor washer = Actor.machine(record.getMachineId());
		Optional<WasherLoad> match = loads.findStartedAndLock(record.getMachineId())
			.filter(load -> load.matches(record.getCycleStartedAt(), record.getReceivedAt()));
		match.ifPresent(record::matchTo);

		Map<String, Object> after = new HashMap<>();
		after.put("result", record.getResult());
		after.put("washerLoad", record.getWasherLoadId());
		auditLog.record(washer, AuditAction.CYCLE_RECORD_RECEIVED, "CYCLE_RECORD", record.getCycleId(), null, after,
				null);

		match.ifPresent(load -> loadService.finish(load, record.getResult(), washer));
	}

	record Receipt(CycleRecord record, boolean isNew) {
	}

}
