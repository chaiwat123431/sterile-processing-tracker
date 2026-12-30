package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The fields of a cycle record that decide what happens. The format is documented in
 * docs/cycle-record.md of the washer-disinfector-controller project.
 */
record CycleRecordContent(String cycleId, String machineId, String programName, Long startEpochS, Double a0,
		CycleResult result, String faultCode) {

	private static final int SCHEMA_VERSION = 1;

	// Assumption: the only program that is meant for real loads.
	private static final Set<String> ALLOWED_PROGRAMS = Set.of("Standard");

	// The target of the washer's Standard program.
	private static final double MIN_A0 = 3000;

	private static final int MAX_CYCLE_ID_LENGTH = 64;

	/** Reads a record and refuses it unless it can count as evidence. */
	static CycleRecordContent read(Map<String, Object> json, JsonMapper jsonMapper) {
		// Checked first, because another version may use the other fields differently.
		if (!Integer.valueOf(SCHEMA_VERSION).equals(json.get("schemaVersion"))) {
			throw refused("SCHEMA_VERSION_UNKNOWN", "Only schemaVersion " + SCHEMA_VERSION + " is supported.");
		}
		CycleRecordContent record = convert(json, jsonMapper);
		record.requireAllowedProgram();
		record.requireStartTime();
		record.requireConsistency();
		return record;
	}

	Instant cycleStart() {
		return Instant.ofEpochSecond(startEpochS);
	}

	private static CycleRecordContent convert(Map<String, Object> json, JsonMapper jsonMapper) {
		CycleRecordContent record;
		try {
			record = jsonMapper.convertValue(json, CycleRecordContent.class);
		}
		catch (JacksonException e) {
			throw invalid("A field has the wrong type.");
		}
		if (record.cycleId == null || record.machineId == null || record.programName == null
				|| record.result == null) {
			throw invalid("cycleId, machineId, programName and result are required.");
		}
		if (record.cycleId.length() > MAX_CYCLE_ID_LENGTH) {
			throw invalid("cycleId is too long.");
		}
		return record;
	}

	private void requireAllowedProgram() {
		if (!ALLOWED_PROGRAMS.contains(programName)) {
			throw refused("PROGRAM_NOT_ALLOWED", "This program does not count as evidence.");
		}
	}

	private void requireStartTime() {
		if (startEpochS == null || startEpochS <= 0) {
			throw refused("START_TIME_MISSING", "Without a start time the cycleId is not unique.");
		}
	}

	private void requireConsistency() {
		if (!cycleId.startsWith(machineId + "-" + startEpochS + "-")) {
			throw inconsistent("The cycleId does not belong to this machine and start time.");
		}
		if (result == CycleResult.PASS && faultCode != null) {
			throw inconsistent("A PASS cannot have a fault code.");
		}
		if (result == CycleResult.FAIL && faultCode == null) {
			throw inconsistent("A FAIL needs a fault code.");
		}
		if (result == CycleResult.PASS && (a0 == null || a0 < MIN_A0)) {
			throw inconsistent("A PASS needs an A0 of at least 3000.");
		}
	}

	private static ApiException invalid(String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
	}

	private static ApiException inconsistent(String message) {
		return refused("RECORD_INCONSISTENT", message);
	}

	private static ApiException refused(String code, String message) {
		return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
	}

}
