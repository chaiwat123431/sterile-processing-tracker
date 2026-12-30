package io.github.chaiwat123431.tracker.sterilizing;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.instrumentset.InstrumentSetService;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

/** Issues a set to a case. It belongs here because it depends on the sterilizer load. */
@Service
class IssueService {

	private final InstrumentSetService sets;

	private final SterilizerLoadRepository loads;

	IssueService(InstrumentSetService sets, SterilizerLoadRepository loads) {
		this.sets = sets;
		this.loads = loads;
	}

	/** Returns the indicator result at this moment, so the caller can warn about it. */
	@Transactional
	IndicatorResult issue(String barcode, String caseReference, long expectedVersion, LoggedInUser user) {
		SterilizerLoad load = sets.currentSterilizerLoad(barcode)
			.flatMap(loads::findById)
			.filter(candidate -> candidate.getIndicatorResult() != null)
			.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SET_NOT_STERILE",
					"This set has not passed sterilization in this round."));
		if (load.isRecalled()) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_RECALLED", "The load of this set was recalled.");
		}
		// A recall may start right now. It locks the set, so this change then fails on
		// the version of the set.
		IndicatorResult indicator = load.getIndicatorResult();
		sets.issue(barcode, caseReference, expectedVersion, indicator.name(), Actor.user(user));
		return indicator;
	}

}
