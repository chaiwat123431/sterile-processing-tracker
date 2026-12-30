package io.github.chaiwat123431.tracker.instrumentset;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditEvent;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
class InstrumentSetService {

	private static final String ENTITY_TYPE = "INSTRUMENT_SET";

	private final InstrumentSetRepository sets;

	private final ReprocessingRoundRepository rounds;

	private final AuditLog auditLog;

	InstrumentSetService(InstrumentSetRepository sets, ReprocessingRoundRepository rounds, AuditLog auditLog) {
		this.sets = sets;
		this.rounds = rounds;
		this.auditLog = auditLog;
	}

	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	public SetDetails register(String barcode, String name, LoggedInUser user) {
		InstrumentSet set = new InstrumentSet(barcode, name);
		try {
			sets.saveAndFlush(set);
		}
		catch (DataIntegrityViolationException e) {
			// Checking first would still let two equal requests through at the same moment.
			throw new ApiException(HttpStatus.CONFLICT, "BARCODE_TAKEN", "A set with this barcode already exists.");
		}
		rounds.save(new ReprocessingRound(set.getId(), 1));
		auditLog.record(user, AuditAction.SET_REGISTERED, ENTITY_TYPE, set.getId(), null,
				Map.of("barcode", barcode, "name", name, "state", set.getState(), "round", 1), null);
		return details(set);
	}

	@Transactional
	public SetDetails changeState(String barcode, SetState to, long expectedVersion, String reason,
			LoggedInUser user) {
		InstrumentSet set = find(barcode);
		if (set.getVersion() != expectedVersion) {
			throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
					"Someone else changed this. Reload and try again.");
		}

		int round = rounds.countBySetId(set.getId());
		Map<String, Object> before = Map.of("state", set.getState(), "round", round);

		set.changeState(to, user.getRole(), reason);
		// Without this flush the new round is inserted first, and a concurrent change
		// fails on the round number instead of the version.
		sets.flush();

		if (to == SetState.DECONTAMINATION) {
			round++;
			rounds.save(new ReprocessingRound(set.getId(), round));
		}
		auditLog.record(user, AuditAction.SET_STATE_CHANGED, ENTITY_TYPE, set.getId(), before,
				Map.of("state", set.getState(), "round", round), reason);
		return details(set);
	}

	@Transactional(readOnly = true)
	public List<InstrumentSet> list() {
		return sets.findAll(Sort.by("barcode"));
	}

	@Transactional(readOnly = true)
	public SetDetails details(String barcode) {
		return details(find(barcode));
	}

	@Transactional(readOnly = true)
	public List<AuditEvent> history(String barcode) {
		return auditLog.history(ENTITY_TYPE, find(barcode).getId());
	}

	private InstrumentSet find(String barcode) {
		return sets.findByBarcode(barcode)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SET_NOT_FOUND", "No set has this barcode."));
	}

	private SetDetails details(InstrumentSet set) {
		return new SetDetails(set, rounds.findBySetIdOrderByRoundNumber(set.getId()));
	}

	record SetDetails(InstrumentSet set, List<ReprocessingRound> rounds) {
	}

}
