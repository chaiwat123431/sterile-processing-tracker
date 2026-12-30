package io.github.chaiwat123431.tracker.instrumentset;

import static io.github.chaiwat123431.tracker.instrumentset.SetState.DECONTAMINATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.INSPECTION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.IN_USE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.QUARANTINE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STERILIZATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STORAGE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.WASHING;
import static io.github.chaiwat123431.tracker.user.Role.SUPERVISOR;
import static io.github.chaiwat123431.tracker.user.Role.TECHNICIAN;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.Role;

/** The transition table from docs/design.md. Anything that is not listed is refused. */
final class SetTransitions {

	private static final List<Rule> RULES = List.of(
			needsLoad(DECONTAMINATION, WASHING),
			needsLoad(WASHING, INSPECTION),
			needsLoad(WASHING, DECONTAMINATION),
			needsLoad(INSPECTION, STERILIZATION),
			byUser(INSPECTION, DECONTAMINATION, TECHNICIAN, true),
			needsLoad(STERILIZATION, STORAGE),
			needsLoad(STERILIZATION, DECONTAMINATION),
			// Issuing a set depends on whether its sterilizer load was recalled.
			needsLoad(STORAGE, IN_USE),
			byUser(STORAGE, DECONTAMINATION, TECHNICIAN, true),
			needsLoad(STORAGE, QUARANTINE),
			byUser(IN_USE, DECONTAMINATION, TECHNICIAN, false),
			byUser(QUARANTINE, DECONTAMINATION, SUPERVISOR, true));

	private SetTransitions() {
	}

	static void check(SetState from, SetState to, Role role, String reason) {
		Rule rule = RULES.stream()
			.filter(candidate -> candidate.from == from && candidate.to == to)
			.findFirst()
			.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "TRANSITION_NOT_ALLOWED",
					"A set cannot go from " + from + " to " + to + "."));

		if (rule.needsLoad) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_REQUIRED",
					"Going from " + from + " to " + to + " needs a washer or sterilizer load.");
		}
		if (!role.covers(rule.role)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only a supervisor can do this.");
		}
		if (rule.needsReason && !StringUtils.hasText(reason)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "This change needs a reason.");
		}
	}

	private static Rule needsLoad(SetState from, SetState to) {
		return new Rule(from, to, true, TECHNICIAN, false);
	}

	private static Rule byUser(SetState from, SetState to, Role role, boolean needsReason) {
		return new Rule(from, to, false, role, needsReason);
	}

	private record Rule(SetState from, SetState to, boolean needsLoad, Role role, boolean needsReason) {
	}

}
