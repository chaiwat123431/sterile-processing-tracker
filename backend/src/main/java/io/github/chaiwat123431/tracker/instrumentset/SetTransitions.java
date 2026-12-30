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
			byLoad(DECONTAMINATION, WASHING),
			byLoad(WASHING, INSPECTION),
			byLoad(WASHING, DECONTAMINATION),
			byLoad(INSPECTION, STERILIZATION),
			byUser(INSPECTION, DECONTAMINATION, TECHNICIAN, true),
			byLoad(STERILIZATION, STORAGE),
			byLoad(STERILIZATION, DECONTAMINATION),
			// Issuing a set depends on whether its sterilizer load was recalled.
			byLoad(STORAGE, IN_USE),
			byUser(STORAGE, DECONTAMINATION, TECHNICIAN, true),
			byLoad(STORAGE, QUARANTINE),
			byUser(IN_USE, DECONTAMINATION, TECHNICIAN, false),
			byUser(QUARANTINE, DECONTAMINATION, SUPERVISOR, true));

	private SetTransitions() {
	}

	/** A change that a user asks for directly. */
	static void checkByUser(SetState from, SetState to, Role role, String reason) {
		Rule rule = find(from, to);
		if (rule.byLoad) {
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

	/** A change that follows from what happened to the load holding the set. */
	static void checkByLoad(SetState from, SetState to) {
		if (!find(from, to).byLoad) {
			throw notAllowed(from, to);
		}
	}

	private static Rule find(SetState from, SetState to) {
		return RULES.stream()
			.filter(rule -> rule.from == from && rule.to == to)
			.findFirst()
			.orElseThrow(() -> notAllowed(from, to));
	}

	private static ApiException notAllowed(SetState from, SetState to) {
		return new ApiException(HttpStatus.CONFLICT, "TRANSITION_NOT_ALLOWED",
				"A set cannot go from " + from + " to " + to + ".");
	}

	private static Rule byLoad(SetState from, SetState to) {
		return new Rule(from, to, true, TECHNICIAN, false);
	}

	private static Rule byUser(SetState from, SetState to, Role role, boolean needsReason) {
		return new Rule(from, to, false, role, needsReason);
	}

	private record Rule(SetState from, SetState to, boolean byLoad, Role role, boolean needsReason) {
	}

}
