package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.AppUserRepository;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import tools.jackson.databind.json.JsonMapper;

@Service
class CycleRecordService {

	private static final String ENTITY_TYPE = "CYCLE_RECORD";

	private final CycleRecordRepository records;

	private final WasherLoadRepository loads;

	private final WasherLoadService loadService;

	private final AppUserRepository users;

	private final AuditLog auditLog;

	private final JsonMapper jsonMapper;

	CycleRecordService(CycleRecordRepository records, WasherLoadRepository loads, WasherLoadService loadService,
			AppUserRepository users, AuditLog auditLog, JsonMapper jsonMapper) {
		this.records = records;
		this.loads = loads;
		this.loadService = loadService;
		this.users = users;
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

	/** Never touches a load or a set. */
	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	CycleRecord review(String cycleId, String reason, LoggedInUser user) {
		CycleRecord record = records.findAndLock(cycleId)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RECORD_NOT_FOUND",
					"No cycle record has this cycleId."));
		record.review(users.findById(user.getId()).orElseThrow(), reason);
		auditLog.record(Actor.user(user), AuditAction.CYCLE_RECORD_REVIEWED, ENTITY_TYPE, cycleId,
				Map.of("reviewed", false), Map.of("reviewed", true), reason);
		return record;
	}

	private void process(CycleRecord record) {
		Actor washer = Actor.machine(record.getMachineId());
		Optional<WasherLoad> match = loads.findStartedAndLock(record.getMachineId())
			.filter(load -> load.matches(record.getCycleStartedAt(), record.getReceivedAt()));
		match.ifPresent(record::matchTo);

		Map<String, Object> after = new HashMap<>();
		after.put("result", record.getResult());
		after.put("washerLoad", record.getWasherLoadId());
		auditLog.record(washer, AuditAction.CYCLE_RECORD_RECEIVED, ENTITY_TYPE, record.getCycleId(), null, after,
				null);

		match.ifPresent(load -> loadService.finish(load, record.getResult(), washer));
	}

	record Receipt(CycleRecord record, boolean isNew) {
	}

}
