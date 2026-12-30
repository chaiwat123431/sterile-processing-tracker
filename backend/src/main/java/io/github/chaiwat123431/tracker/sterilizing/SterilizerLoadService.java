package io.github.chaiwat123431.tracker.sterilizing;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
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
class SterilizerLoadService {

	private final SterilizerLoadRepository loads;

	private final InstrumentSetService sets;

	private final MachineService machines;

	private final AuditLog auditLog;

	SterilizerLoadService(SterilizerLoadRepository loads, InstrumentSetService sets, MachineService machines,
			AuditLog auditLog) {
		this.loads = loads;
		this.sets = sets;
		this.machines = machines;
		this.auditLog = auditLog;
	}

	@Transactional
	Long create(String machineId, LoggedInUser user) {
		machines.requireMachine(machineId, MachineType.STERILIZER);
		SterilizerLoad load = loads.save(new SterilizerLoad(machineId));
		audit(load, user, AuditAction.LOAD_CREATED, null);
		return load.getId();
	}

	@Transactional
	void addSet(Long id, String barcode, LoggedInUser user) {
		findToChangeContent(id).requireOpen();
		sets.addToLoad(LoadType.STERILIZER, id, barcode, Actor.user(user));
	}

	@Transactional
	void removeSet(Long id, String barcode, LoggedInUser user) {
		findToChangeContent(id).requireOpen();
		sets.removeFromLoad(LoadType.STERILIZER, id, barcode, Actor.user(user));
	}

	@Transactional
	void start(Long id, long expectedVersion, LoggedInUser user) {
		SterilizerLoad load = find(id);
		load.requireOpen();
		if (load.getVersion() != expectedVersion) {
			throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
					"Someone else changed this. Reload and try again.");
		}
		if (sets.loadContent(LoadType.STERILIZER, id).isEmpty()) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_EMPTY", "Scan at least one set before starting.");
		}

		SterilizerLoadStatus before = load.getStatus();
		load.start();
		try {
			loads.saveAndFlush(load);
		}
		catch (DataIntegrityViolationException e) {
			throw new ApiException(HttpStatus.CONFLICT, "MACHINE_BUSY", "This machine already has a started load.");
		}
		audit(load, user, AuditAction.LOAD_STARTED, before);
		sets.moveLoad(LoadType.STERILIZER, id, SetState.STERILIZATION, Actor.user(user), null);
	}

	@Transactional
	void finish(Long id, CycleResult result, LoggedInUser user) {
		SterilizerLoad load = find(id);
		SterilizerLoadStatus before = load.getStatus();
		load.finish(result);
		loads.flush();
		audit(load, user, AuditAction.LOAD_FINISHED, before);
		SetState next = result == CycleResult.PASS ? SetState.STORAGE : SetState.DECONTAMINATION;
		sets.moveLoad(LoadType.STERILIZER, id, next, Actor.user(user), null);
	}

	@Transactional(readOnly = true)
	List<SterilizerLoad> list() {
		return loads.findAll(Sort.by("id").descending());
	}

	@Transactional(readOnly = true)
	LoadDetails details(Long id) {
		return new LoadDetails(find(id), sets.loadContent(LoadType.STERILIZER, id));
	}

	private SterilizerLoad find(Long id) {
		return loads.findById(id).orElseThrow(SterilizerLoadService::notFound);
	}

	private SterilizerLoad findToChangeContent(Long id) {
		return loads.findToChangeContent(id).orElseThrow(SterilizerLoadService::notFound);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "LOAD_NOT_FOUND", "No sterilizer load has this id.");
	}

	private void audit(SterilizerLoad load, LoggedInUser user, AuditAction action, SterilizerLoadStatus before) {
		auditLog.record(Actor.user(user), action, "STERILIZER_LOAD", load.getId().toString(),
				before == null ? null : Map.of("status", before),
				Map.of("status", load.getStatus(), "machine", load.getMachineId()), null);
	}

	record LoadDetails(SterilizerLoad load, List<SetSummary> sets) {
	}

}
