package io.github.chaiwat123431.tracker.instrumentset;

/** The two kinds of loads, with the state a set must be in to go into one. */
public enum LoadType {

	WASHER(SetState.DECONTAMINATION, "washerLoad"), STERILIZER(SetState.INSPECTION, "sterilizerLoad");

	private final SetState requiredState;

	private final String auditName;

	LoadType(SetState requiredState, String auditName) {
		this.requiredState = requiredState;
		this.auditName = auditName;
	}

	SetState getRequiredState() {
		return requiredState;
	}

	String getAuditName() {
		return auditName;
	}

}
