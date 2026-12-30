package io.github.chaiwat123431.tracker.instrumentset;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditEvent;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

@Service
public class InstrumentSetService {

	static final String ENTITY_TYPE = "INSTRUMENT_SET";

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
		requireVersion(set, expectedVersion);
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

	@Transactional
	SetDetails inspect(String barcode, InspectionResult result, long expectedVersion, String reason,
			LoggedInUser user) {
		InstrumentSet set = find(barcode);
		requireVersion(set, expectedVersion);
		requireState(set, SetState.INSPECTION);
		ReprocessingRound round = currentRound(set);
		if (result == InspectionResult.PASS && round.getInspectionResult() == InspectionResult.PASS) {
			throw new ApiException(HttpStatus.CONFLICT, "ALREADY_INSPECTED", "This set already passed inspection.");
		}
		if (result == InspectionResult.FAIL) {
			if (!StringUtils.hasText(reason)) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "A failed inspection needs a reason.");
			}
			// A PASS can still be corrected, but the load must not lose a set unnoticed.
			requireNotInLoad(round, LoadType.STERILIZER);
		}

		round.setInspectionResult(result);
		audit(set, Actor.user(user), AuditAction.SET_INSPECTED, Map.of("round", round.getRoundNumber()),
				Map.of("round", round.getRoundNumber(), "inspection", result), reason);
		if (result == InspectionResult.FAIL) {
			apply(set, set::failInspection, Actor.user(user), reason);
		}
		return details(set);
	}

	/** The indicator result is only passed on to the audit event. The caller has checked it. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void issue(String barcode, String caseReference, long expectedVersion, String indicatorResult,
			Actor actor) {
		InstrumentSet set = find(barcode);
		requireVersion(set, expectedVersion);
		ReprocessingRound round = currentRound(set);
		apply(set, set::issue, actor, null);
		round.use(caseReference);
		audit(set, actor, AuditAction.SET_ISSUED, Map.of("round", round.getRoundNumber()),
				Map.of("round", round.getRoundNumber(), "caseReference", caseReference, "sterilizerLoad",
						round.getLoadId(LoadType.STERILIZER), "indicator", indicatorResult),
				null);
	}

	@Transactional(readOnly = true)
	public Optional<Long> currentSterilizerLoad(String barcode) {
		return Optional.ofNullable(currentRound(find(barcode)).getLoadId(LoadType.STERILIZER));
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void addToLoad(LoadType type, Long loadId, String barcode, Actor actor) {
		InstrumentSet set = find(barcode);
		requireState(set, type.getRequiredState());
		ReprocessingRound round = currentRound(set);
		requireNotInLoad(round, type);
		if (type == LoadType.STERILIZER && round.getInspectionResult() != InspectionResult.PASS) {
			throw new ApiException(HttpStatus.CONFLICT, "INSPECTION_REQUIRED",
					"This set has not passed inspection in this round.");
		}
		round.setLoadId(type, loadId);
		audit(set, actor, AuditAction.SET_ADDED_TO_LOAD, Map.of("round", round.getRoundNumber()),
				Map.of("round", round.getRoundNumber(), type.getAuditName(), loadId), null);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void removeFromLoad(LoadType type, Long loadId, String barcode, Actor actor) {
		InstrumentSet set = find(barcode);
		ReprocessingRound round = currentRound(set);
		if (!loadId.equals(round.getLoadId(type))) {
			throw new ApiException(HttpStatus.NOT_FOUND, "SET_NOT_IN_LOAD", "This set is not in the load.");
		}
		round.setLoadId(type, null);
		audit(set, actor, AuditAction.SET_REMOVED_FROM_LOAD,
				Map.of("round", round.getRoundNumber(), type.getAuditName(), loadId),
				Map.of("round", round.getRoundNumber()), null);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void moveLoad(LoadType type, Long loadId, SetState to, Actor actor, String reason) {
		for (InstrumentSet set : inLoad(type, loadId)) {
			apply(set, () -> set.changeStateByLoad(to), actor, reason);
		}
	}

	@Transactional(propagation = Propagation.MANDATORY)
	void quarantine(InstrumentSet set, Actor actor, String reason) {
		apply(set, () -> set.changeStateByLoad(SetState.QUARANTINE), actor, reason);
	}

	@Transactional(readOnly = true)
	public List<SetSummary> loadContent(LoadType type, Long loadId) {
		return inLoad(type, loadId).stream()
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

	private List<InstrumentSet> inLoad(LoadType type, Long loadId) {
		List<ReprocessingRound> loadRounds = type == LoadType.WASHER ? rounds.findByWasherLoadIdOrderById(loadId)
				: rounds.findBySterilizerLoadIdOrderById(loadId);
		return sets.findByIdInOrderById(loadRounds.stream().map(ReprocessingRound::getSetId).toList());
	}

	private static void requireVersion(InstrumentSet set, long expectedVersion) {
		if (set.getVersion() != expectedVersion) {
			throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
					"Someone else changed this. Reload and try again.");
		}
	}

	private static void requireState(InstrumentSet set, SetState state) {
		if (set.getState() != state) {
			throw new ApiException(HttpStatus.CONFLICT, "SET_NOT_READY",
					"The set must be in " + state + ", but it is in " + set.getState() + ".");
		}
	}

	private static void requireNotInLoad(ReprocessingRound round, LoadType type) {
		if (round.getLoadId(type) != null) {
			throw new ApiException(HttpStatus.CONFLICT, "SET_ALREADY_IN_LOAD",
					"This set is in load " + round.getLoadId(type) + ".");
		}
	}

	private SetDetails details(InstrumentSet set) {
		return new SetDetails(set, rounds.findBySetIdOrderByRoundNumber(set.getId()));
	}

	record SetDetails(InstrumentSet set, List<ReprocessingRound> rounds) {
	}

}
