package io.github.chaiwat123431.tracker.instrumentset;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditEvent;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
public class InstrumentSetService {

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
	SetDetails register(String barcode, String name, LoggedInUser user) {
		InstrumentSet set = new InstrumentSet(barcode, name);
		try {
			sets.saveAndFlush(set);
		}
		catch (DataIntegrityViolationException e) {
			// Checking first would still let two equal requests through at the same moment.
			throw new ApiException(HttpStatus.CONFLICT, "BARCODE_TAKEN", "A set with this barcode already exists.");
		}
		rounds.save(new ReprocessingRound(set.getId(), 1));
		audit(set, Actor.user(user), AuditAction.SET_REGISTERED, null,
				Map.of("barcode", barcode, "name", name, "state", set.getState(), "round", 1), null);
		return details(set);
	}

	@Transactional
	SetDetails changeState(String barcode, SetState to, long expectedVersion, String reason, LoggedInUser user) {
		InstrumentSet set = find(barcode);
		if (set.getVersion() != expectedVersion) {
			throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
					"Someone else changed this. Reload and try again.");
		}
		apply(set, () -> set.changeState(to, user.getRole(), reason), Actor.user(user), reason);
		return details(set);
	}

	@Transactional(readOnly = true)
	List<InstrumentSet> list() {
		return sets.findAll(Sort.by("barcode"));
	}

	@Transactional(readOnly = true)
	SetDetails details(String barcode) {
		return details(find(barcode));
	}

	@Transactional(readOnly = true)
	List<AuditEvent> history(String barcode) {
		return auditLog.history(ENTITY_TYPE, find(barcode).getId().toString());
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void addToWasherLoad(String barcode, Long loadId, Actor actor) {
		InstrumentSet set = find(barcode);
		if (set.getState() != SetState.DECONTAMINATION) {
			throw new ApiException(HttpStatus.CONFLICT, "SET_NOT_READY",
					"Only a set in DECONTAMINATION can go into a washer load. This one is in " + set.getState() + ".");
		}
		ReprocessingRound round = currentRound(set);
		if (round.getWasherLoadId() != null) {
			throw new ApiException(HttpStatus.CONFLICT, "SET_ALREADY_IN_LOAD",
					"This set is already in washer load " + round.getWasherLoadId() + ".");
		}
		round.setWasherLoadId(loadId);
		audit(set, actor, AuditAction.SET_ADDED_TO_LOAD, Map.of("round", round.getRoundNumber()),
				Map.of("round", round.getRoundNumber(), "washerLoad", loadId), null);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void removeFromWasherLoad(String barcode, Long loadId, Actor actor) {
		InstrumentSet set = find(barcode);
		ReprocessingRound round = currentRound(set);
		if (!loadId.equals(round.getWasherLoadId())) {
			throw new ApiException(HttpStatus.NOT_FOUND, "SET_NOT_IN_LOAD", "This set is not in the load.");
		}
		round.setWasherLoadId(null);
		audit(set, actor, AuditAction.SET_REMOVED_FROM_LOAD,
				Map.of("round", round.getRoundNumber(), "washerLoad", loadId), Map.of("round", round.getRoundNumber()),
				null);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void moveWasherLoad(Long loadId, SetState to, Actor actor, String reason) {
		for (InstrumentSet set : inWasherLoad(loadId)) {
			apply(set, () -> set.changeStateByLoad(to), actor, reason);
		}
	}

	@Transactional(readOnly = true)
	public List<SetSummary> washerLoadContent(Long loadId) {
		return inWasherLoad(loadId).stream()
			.map(set -> new SetSummary(set.getBarcode(), set.getName(), set.getState()))
			.toList();
	}

	private void apply(InstrumentSet set, Runnable change, Actor actor, String reason) {
		int round = currentRound(set).getRoundNumber();
		Map<String, Object> before = Map.of("state", set.getState(), "round", round);

		change.run();
		// Without this flush the new round is inserted first, and a concurrent change
		// fails on the round number instead of the version.
		sets.flush();

		if (set.getState() == SetState.DECONTAMINATION) {
			round++;
			rounds.save(new ReprocessingRound(set.getId(), round));
		}
		audit(set, actor, AuditAction.SET_STATE_CHANGED, before, Map.of("state", set.getState(), "round", round),
				reason);
	}

	private void audit(InstrumentSet set, Actor actor, AuditAction action, Map<String, Object> before,
			Map<String, Object> after, String reason) {
		auditLog.record(actor, action, ENTITY_TYPE, set.getId().toString(), before, after, reason);
	}

	private InstrumentSet find(String barcode) {
		return sets.findByBarcode(barcode)
			.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SET_NOT_FOUND", "No set has this barcode."));
	}

	private ReprocessingRound currentRound(InstrumentSet set) {
		return rounds.findFirstBySetIdOrderByRoundNumberDesc(set.getId());
	}

	private List<InstrumentSet> inWasherLoad(Long loadId) {
		List<Long> setIds = rounds.findByWasherLoadIdOrderById(loadId)
			.stream()
			.map(ReprocessingRound::getSetId)
			.toList();
		return sets.findAllById(setIds);
	}

	private SetDetails details(InstrumentSet set) {
		return new SetDetails(set, rounds.findBySetIdOrderByRoundNumber(set.getId()));
	}

	record SetDetails(InstrumentSet set, List<ReprocessingRound> rounds) {
	}

}
