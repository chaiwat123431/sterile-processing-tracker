package io.github.chaiwat123431.tracker.instrumentset;

import static io.github.chaiwat123431.tracker.instrumentset.SetState.DECONTAMINATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.INSPECTION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.IN_USE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.QUARANTINE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STERILIZATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STORAGE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.WASHING;
import static io.github.chaiwat123431.tracker.instrumentset.SetTransitions.Trigger.INSPECTION_RESULT;
import static io.github.chaiwat123431.tracker.instrumentset.SetTransitions.Trigger.ISSUE;
import static io.github.chaiwat123431.tracker.instrumentset.SetTransitions.Trigger.LOAD;
import static io.github.chaiwat123431.tracker.instrumentset.SetTransitions.Trigger.USER;
import static io.github.chaiwat123431.tracker.user.Role.SUPERVISOR;
import static io.github.chaiwat123431.tracker.user.Role.TECHNICIAN;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.Role;

/** The transition table from docs/design.md. Anything that is not listed is refused. */
final class SetTransitions {

	/** What makes a set change its state. */
	enum Trigger {

		/** A user asks for the new state directly. */
		USER,
		/** Something happened to the load holding the set. */
		LOAD, INSPECTION_RESULT, ISSUE

	}

	private static final List<Rule> RULES = List.of(
			new Rule(DECONTAMINATION, WASHING, LOAD),
			new Rule(WASHING, INSPECTION, LOAD),
			new Rule(WASHING, DECONTAMINATION, LOAD),
			new Rule(INSPECTION, STERILIZATION, LOAD),
			new Rule(INSPECTION, DECONTAMINATION, INSPECTION_RESULT),
			new Rule(STERILIZATION, STORAGE, LOAD),
			new Rule(STERILIZATION, DECONTAMINATION, LOAD),
			new Rule(STORAGE, IN_USE, ISSUE),
			new Rule(STORAGE, DECONTAMINATION, USER, TECHNICIAN, true),
			new Rule(STORAGE, QUARANTINE, LOAD),
			new Rule(IN_USE, DECONTAMINATION, USER, TECHNICIAN, false),
			new Rule(QUARANTINE, DECONTAMINATION, USER, SUPERVISOR, true));

	private SetTransitions() {
	}

	static void checkByUser(SetState from, SetState to, Role role, String reason) {
		Rule rule = find(from, to);
		if (rule.trigger == LOAD) {
			throw new ApiException(HttpStatus.CONFLICT, "LOAD_REQUIRED",
					"Going from " + from + " to " + to + " needs a washer or sterilizer load.");
		}
		if (rule.trigger != USER) {
			throw new ApiException(HttpStatus.CONFLICT, "OTHER_ENDPOINT_REQUIRED",
					"Inspecting and issuing a set have their own endpoints.");
		}
		if (!role.covers(rule.role)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only a supervisor can do this.");
		}
		if (rule.needsReason && !StringUtils.hasText(reason)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "This change needs a reason.");
		}
	}

	/** For all other triggers. Their own conditions are checked where they happen. */
	static void check(SetState from, SetState to, Trigger trigger) {
		if (find(from, to).trigger != trigger) {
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

	private record Rule(SetState from, SetState to, Trigger trigger, Role role, boolean needsReason) {

		Rule(SetState from, SetState to, Trigger trigger) {
			this(from, to, trigger, TECHNICIAN, false);
		}

	}

}
