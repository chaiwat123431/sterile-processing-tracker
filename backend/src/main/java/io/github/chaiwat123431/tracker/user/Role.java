package io.github.chaiwat123431.tracker.user;

public enum Role {

	TECHNICIAN, SUPERVISOR;

	/** A supervisor can do everything a technician can. */
	public boolean covers(Role required) {
		return this == required || this == SUPERVISOR;
	}

}
