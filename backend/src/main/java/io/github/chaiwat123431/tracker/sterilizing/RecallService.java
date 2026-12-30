package io.github.chaiwat123431.tracker.sterilizing;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.chaiwat123431.tracker.audit.Actor;
import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditLog;
import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.instrumentset.RecalledSetDetails;
import io.github.chaiwat123431.tracker.instrumentset.RecalledSetService;
import io.github.chaiwat123431.tracker.user.LoggedInUser;

/** Indicator results and recalls. A failed indicator and a supervisor use the same recall. */
@Service
class RecallService {

	private final SterilizerLoadRepository loads;

	private final RecalledSetService recalledSets;

	private final AuditLog auditLog;

	RecallService(SterilizerLoadRepository loads, RecalledSetService recalledSets, AuditLog auditLog) {
		this.loads = loads;
		this.recalledSets = recalledSets;
		this.auditLog = auditLog;
	}

	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	void recordIndicator(Long id, IndicatorResult result, LoggedInUser user) {
		SterilizerLoad load = findAndLock(id);
		IndicatorResult before = load.getIndicatorResult();
		load.recordIndicator(result);
		audit(load, user, AuditAction.INDICATOR_RECORDED, Map.of("indicator", before), Map.of("indicator", result),
				null);
		if (result == IndicatorResult.FAIL && !load.isRecalled()) {
			recall(load, "Biological indicator failed", user);
		}
	}

	@PreAuthorize("hasRole('SUPERVISOR')")
	@Transactional
	void recallByHand(Long id, String reason, LoggedInUser user) {
		recall(findAndLock(id), reason, user);
	}

	@Transactional(readOnly = true)
	RecallReport report(Long id) {
		SterilizerLoad load = loads.findById(id).orElseThrow(RecallService::notFound);
		if (!load.isRecalled()) {
			throw new ApiException(HttpStatus.NOT_FOUND, "NOT_RECALLED", "This load was not recalled.");
		}
		return new RecallReport(load, recalledSets.report(id),
				loads.findToReview(id, load.getMachineId(), load.getStartedAt()));
	}

	private void recall(SterilizerLoad load, String reason, LoggedInUser user) {
		load.recall(reason);
		audit(load, user, AuditAction.LOAD_RECALLED, null, Map.of("recalledAt", load.getRecalledAt().toString()),
				reason);
		recalledSets.recall(load.getId(), Actor.user(user), reason);
	}

	private SterilizerLoad findAndLock(Long id) {
		return loads.findAndLock(id).orElseThrow(RecallService::notFound);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "LOAD_NOT_FOUND", "No sterilizer load has this id.");
	}

	private void audit(SterilizerLoad load, LoggedInUser user, AuditAction action, Map<String, Object> before,
			Map<String, Object> after, String reason) {
		auditLog.record(Actor.user(user), action, "STERILIZER_LOAD", load.getId().toString(), before, after, reason);
	}

	record RecallReport(SterilizerLoad load, List<RecalledSetDetails> sets, List<SterilizerLoad> loadsToReview) {
	}

}
