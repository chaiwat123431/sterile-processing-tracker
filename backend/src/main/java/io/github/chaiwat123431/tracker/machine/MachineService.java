package io.github.chaiwat123431.tracker.machine;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
public class MachineService {

	private final MachineRepository machines;

	private final AuditLog auditLog;

	MachineService(MachineRepository machines, AuditLog auditLog) {
		this.machines = machines;
		this.auditLog = auditLog;
	}

	/** Returns the API key. It is not stored, so this is the only time it can be read. */
	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	String registerWasher(String id, LoggedInUser user) {
		String apiKey = ApiKeys.generate();
		save(new Machine(id, MachineType.WASHER, ApiKeys.hash(apiKey)), user);
		return apiKey;
	}

	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	void registerSterilizer(String id, LoggedInUser user) {
		save(new Machine(id, MachineType.STERILIZER, null), user);
	}

	@Transactional(readOnly = true)
	List<Machine> list() {
		return machines.findAll(Sort.by("id"));
	}

	@Transactional(readOnly = true)
	public void requireMachine(String id, MachineType type) {
		if (!machines.existsByIdAndType(id, type)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "MACHINE_NOT_FOUND", "No " + type + " has this id.");
		}
	}

	private void save(Machine machine, LoggedInUser user) {
		try {
			machines.saveAndFlush(machine);
		}
		catch (DataIntegrityViolationException e) {
			throw new ApiException(HttpStatus.CONFLICT, "MACHINE_ID_TAKEN", "A machine with this id already exists.");
		}
		auditLog.record(Actor.user(user), AuditAction.MACHINE_REGISTERED, "MACHINE", machine.getId(), null,
				Map.of("type", machine.getType()), null);
	}

}
