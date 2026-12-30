package io.github.chaiwat123431.tracker.instrumentset;

import static io.github.chaiwat123431.tracker.instrumentset.SetState.DECONTAMINATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.INSPECTION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.IN_USE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.QUARANTINE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STERILIZATION;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.STORAGE;
import static io.github.chaiwat123431.tracker.instrumentset.SetState.WASHING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.user.Role;

class SetTransitionsTest {

	private static final Map<SetState, Set<SetState>> ALLOWED = Map.of(
			STORAGE, Set.of(DECONTAMINATION),
			IN_USE, Set.of(DECONTAMINATION),
			QUARANTINE, Set.of(DECONTAMINATION));

	private static final Map<SetState, Set<SetState>> NEEDS_LOAD = Map.of(
			DECONTAMINATION, Set.of(WASHING),
			WASHING, Set.of(INSPECTION, DECONTAMINATION),
			INSPECTION, Set.of(STERILIZATION),
			STERILIZATION, Set.of(STORAGE, DECONTAMINATION),
			STORAGE, Set.of(QUARANTINE));

	private static final Map<SetState, Set<SetState>> HAS_OWN_ENDPOINT = Map.of(
			INSPECTION, Set.of(DECONTAMINATION),
			STORAGE, Set.of(IN_USE));

	static Stream<Arguments> everyPair() {
		return Arrays.stream(SetState.values())
			.flatMap(from -> Arrays.stream(SetState.values()).map(to -> Arguments.of(from, to)));
	}

	@ParameterizedTest
	@MethodSource("everyPair")
	void everyPairIsAllowedOrRefused(SetState from, SetState to) {
		InstrumentSet set = setIn(from);

		ApiException refusal = tryChange(set, to, Role.SUPERVISOR, "a reason");

		if (ALLOWED.getOrDefault(from, Set.of()).contains(to)) {
			assertThat(refusal).isNull();
			assertThat(set.getState()).isEqualTo(to);
		}
		else {
			assertThat(refusal.getCode()).isEqualTo(expectedRefusal(from, to));
			assertThat(set.getState()).isEqualTo(from);
		}
	}

	private static String expectedRefusal(SetState from, SetState to) {
		if (NEEDS_LOAD.getOrDefault(from, Set.of()).contains(to)) {
			return "LOAD_REQUIRED";
		}
		return HAS_OWN_ENDPOINT.getOrDefault(from, Set.of()).contains(to) ? "OTHER_ENDPOINT_REQUIRED"
				: "TRANSITION_NOT_ALLOWED";
	}

	@ParameterizedTest
	@EnumSource
	void onlyASetInInspectionCanFailInspection(SetState from) {
		InstrumentSet set = setIn(from);

		ApiException refusal = catchThrowableOfType(ApiException.class, set::failInspection);

		assertThat(refusal == null).isEqualTo(from == INSPECTION);
		assertThat(set.getState()).isEqualTo(from == INSPECTION ? DECONTAMINATION : from);
	}

	@ParameterizedTest
	@EnumSource
	void onlyASetInStorageCanBeIssued(SetState from) {
		InstrumentSet set = setIn(from);

		ApiException refusal = catchThrowableOfType(ApiException.class, set::issue);

		assertThat(refusal == null).isEqualTo(from == STORAGE);
		assertThat(set.getState()).isEqualTo(from == STORAGE ? IN_USE : from);
	}

	@ParameterizedTest
	@MethodSource("everyPair")
	void aLoadMovesSetsOnlyAlongItsOwnTransitions(SetState from, SetState to) {
		InstrumentSet set = setIn(from);

		ApiException refusal = catchThrowableOfType(ApiException.class, () -> set.changeStateByLoad(to));

		boolean allowed = NEEDS_LOAD.getOrDefault(from, Set.of()).contains(to);
		assertThat(refusal == null).isEqualTo(allowed);
		assertThat(set.getState()).isEqualTo(allowed ? to : from);
	}

	@Test
	void aTechnicianCannotReleaseQuarantine() {
		ApiException refusal = tryChange(setIn(QUARANTINE), DECONTAMINATION, Role.TECHNICIAN, "a reason");

		assertThat(refusal.getCode()).isEqualTo("FORBIDDEN");
	}

	@ParameterizedTest
	@EnumSource(names = { "STORAGE", "QUARANTINE" })
	void aReasonIsRequired(SetState from) {
		assertThat(tryChange(setIn(from), DECONTAMINATION, Role.SUPERVISOR, " ").getCode())
			.isEqualTo("REASON_REQUIRED");
	}

	@Test
	void aTechnicianCanReturnAUsedSetWithoutAReason() {
		assertThat(tryChange(setIn(IN_USE), DECONTAMINATION, Role.TECHNICIAN, null)).isNull();
	}

	private static ApiException tryChange(InstrumentSet set, SetState to, Role role, String reason) {
		return catchThrowableOfType(ApiException.class, () -> set.changeState(to, role, reason));
	}

	private static InstrumentSet setIn(SetState state) {
		InstrumentSet set = new InstrumentSet("SET-1", "Basic set");
		ReflectionTestUtils.setField(set, "state", state);
		return set;
	}

}
