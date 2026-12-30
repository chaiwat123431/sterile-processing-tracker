package io.github.chaiwat123431.tracker.instrumentset;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.instrumentset.RecalledSetDetails.Position;

/** The part of a recall that deals with the sets. */
@Service
public class RecalledSetService {

	private final InstrumentSetRepository sets;

	private final ReprocessingRoundRepository rounds;

	private final RecalledSetRepository recalledSets;

	private final InstrumentSetService setService;

	private final AuditLog auditLog;

	RecalledSetService(InstrumentSetRepository sets, ReprocessingRoundRepository rounds,
			RecalledSetRepository recalledSets, InstrumentSetService setService, AuditLog auditLog) {
		this.sets = sets;
		this.rounds = rounds;
		this.recalledSets = recalledSets;
		this.setService = setService;
		this.auditLog = auditLog;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void recall(Long loadId, Actor actor, String reason) {
		// The rounds are read after the lock. Read earlier, they could miss a set that
		// was issued while this waited.
		for (InstrumentSet set : sets.lockBySterilizerLoad(loadId)) {
			ReprocessingRound affected = affectedRound(set, loadId);
			int currentRound = currentRound(set);
			recalledSets.save(new RecalledSet(affected.getId(), set.getState(), currentRound));
			auditLog.record(actor, AuditAction.SET_RECALLED, InstrumentSetService.ENTITY_TYPE, set.getId().toString(),
					null, Map.of("sterilizerLoad", loadId, "affectedRound", affected.getRoundNumber(), "state",
							set.getState(), "round", currentRound),
					reason);

			// In a later round the set was sterilized again, in another load.
			if (set.getState() == SetState.STORAGE && affected.getRoundNumber() == currentRound) {
				setService.quarantine(set, actor, reason);
			}
		}
	}

	/** All sets of a recalled load, most urgent first. */
	@Transactional(readOnly = true)
	public List<RecalledSetDetails> report(Long loadId) {
		return rounds.findBySterilizerLoadIdOrderById(loadId)
			.stream()
			.map(this::details)
			.sorted(Comparator.comparing(RecalledSetDetails::category).thenComparing(RecalledSetDetails::barcode))
			.toList();
	}

	private RecalledSetDetails details(ReprocessingRound affected) {
		InstrumentSet set = sets.findById(affected.getSetId()).orElseThrow();
		RecalledSet recalled = recalledSets.findByRoundId(affected.getId());
		Position atRecall = new Position(recalled.getStateAtRecall(), recalled.getRoundAtRecall());
		Position now = new Position(set.getState(), currentRound(set));
		return new RecalledSetDetails(set.getBarcode(), set.getName(), category(affected, atRecall, now),
				affected.getRoundNumber(), atRecall, now, affected.getCaseReference(), affected.getUsedAt());
	}

	private static RecallCategory category(ReprocessingRound affected, Position atRecall, Position now) {
		if (affected.getCaseReference() != null) {
			boolean inUseNow = now.equals(new Position(SetState.IN_USE, affected.getRoundNumber()));
			return inUseNow ? RecallCategory.IN_USE : RecallCategory.USED_AND_RETURNED;
		}
		boolean wasInStorage = atRecall.equals(new Position(SetState.STORAGE, affected.getRoundNumber()));
		return wasInStorage ? RecallCategory.QUARANTINED : RecallCategory.RETURNED_UNUSED;
	}

	private ReprocessingRound affectedRound(InstrumentSet set, Long loadId) {
		return rounds.findBySetIdAndSterilizerLoadId(set.getId(), loadId);
	}

	private int currentRound(InstrumentSet set) {
		return rounds.findFirstBySetIdOrderByRoundNumberDesc(set.getId()).getRoundNumber();
	}

}
