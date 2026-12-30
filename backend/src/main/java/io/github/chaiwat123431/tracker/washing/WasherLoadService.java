package io.github.chaiwat123431.tracker.washing;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.instrumentset.InstrumentSetService;
import io.github.chaiwat123431.tracker.instrumentset.LoadType;
import io.github.chaiwat123431.tracker.instrumentset.SetState;
import io.github.chaiwat123431.tracker.instrumentset.SetSummary;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import io.github.chaiwat123431.tracker.machine.MachineService;
import io.github.chaiwat123431.tracker.machine.MachineType;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
class WasherLoadService {

	private final WasherLoadRepository loads;

	private final InstrumentSetService sets;

	private final MachineService machines;

	private final AuditLog auditLog;

	WasherLoadService(WasherLoadRepository loads, InstrumentSetService sets, MachineService machines,
			AuditLog auditLog) {
		this.loads = loads;
		this.sets = sets;
		this.machines = machines;
		this.auditLog = auditLog;
	}

	@Transactional
	Long create(String machineId, LoggedInUser user) {
		machines.requireMachine(machineId, MachineType.WASHER);
		WasherLoad load = loads.save(new WasherLoad(machineId));
		audit(load, Actor.user(user), AuditAction.LOAD_CREATED, null, null);
		return load.getId();
	}

	@Transactional
	void addSet(Long id, String barcode, LoggedInUser user) {
		findToChangeContent(id).requireOpen();
		sets.addToLoad(LoadType.WASHER, id, barcode, Actor.user(user));
	}

	@Transactional
	void removeSet(Long id, String barcode, LoggedInUser user) {
		findToChangeContent(id).requireOpen();
		sets.removeFromLoad(LoadType.WASHER, id, barcode, Actor.user(user));
	}

	@Transactional
	void start(Long id, long expectedVersion, LoggedInUser user) {
		WasherLoad load = find(id);
		load.requireOpen();
		if (load.getVersion() != expectedVersion) {
			throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
					"Someone else changed this. Reload and try again.");
		}
		if (sets.loadContent(LoadType.WASHER, id).isEmpty()) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_EMPTY", "Scan at least one set before starting.");
		}

		WasherLoadStatus before = load.getStatus();
		load.start();
		try {
			loads.saveAndFlush(load);
		}
		catch (DataIntegrityViolationException e) {
			throw new ApiException(HttpStatus.CONFLICT, "MACHINE_BUSY", "This machine already has a started load.");
		}
		audit(load, Actor.user(user), AuditAction.LOAD_STARTED, before, null);
		sets.moveLoad(LoadType.WASHER, id, SetState.WASHING, Actor.user(user), null);
	}

	@Transactional
	void abort(Long id, String reason, LoggedInUser user) {
		WasherLoad load = find(id);
		WasherLoadStatus before = load.getStatus();
		load.abort();
		loads.flush();
		audit(load, Actor.user(user), AuditAction.LOAD_ABORTED, before, reason);
		sets.moveLoad(LoadType.WASHER, id, SetState.DECONTAMINATION, Actor.user(user), reason);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	void finish(WasherLoad load, CycleResult result, Actor washer) {
		WasherLoadStatus before = load.getStatus();
		load.finish(result);
		audit(load, washer, AuditAction.LOAD_FINISHED, before, null);
		SetState next = result == CycleResult.PASS ? SetState.INSPECTION : SetState.DECONTAMINATION;
		sets.moveLoad(LoadType.WASHER, load.getId(), next, washer, null);
	}

	@Transactional(readOnly = true)
	List<WasherLoad> list() {
		return loads.findAll(Sort.by("id").descending());
	}

	@Transactional(readOnly = true)
	LoadDetails details(Long id) {
		return new LoadDetails(find(id), sets.loadContent(LoadType.WASHER, id));
	}

	private WasherLoad find(Long id) {
		return loads.findById(id).orElseThrow(WasherLoadService::notFound);
	}

	private WasherLoad findToChangeContent(Long id) {
		return loads.findToChangeContent(id).orElseThrow(WasherLoadService::notFound);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "LOAD_NOT_FOUND", "No washer load has this id.");
	}

	private void audit(WasherLoad load, Actor actor, AuditAction action, WasherLoadStatus before, String reason) {
		auditLog.record(actor, action, "WASHER_LOAD", load.getId().toString(),
				before == null ? null : Map.of("status", before),
				Map.of("status", load.getStatus(), "machine", load.getMachineId()), reason);
	}

	record LoadDetails(WasherLoad load, List<SetSummary> sets) {
	}

}
