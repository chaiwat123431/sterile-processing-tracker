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
		IndicatorResult indicator = sets.currentSterilizerLoad(barcode)
			.flatMap(loads::findById)
			.map(SterilizerLoad::getIndicatorResult)
			.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SET_NOT_STERILE",
					"This set has not passed sterilization in this round."));
		if (indicator == IndicatorResult.FAIL) {
			throw new ApiException(HttpStatus.CONFLICT, "INDICATOR_FAILED",
					"The biological indicator of this set's load failed.");
		}
		sets.issue(barcode, caseReference, expectedVersion, indicator.name(), Actor.user(user));
		return indicator;
	}

}
