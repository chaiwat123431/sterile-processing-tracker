package io.github.chaiwat123431.tracker.audit;

import io.github.chaiwat123431.tracker.user.LoggedInUser;

/** Who caused a change: either a user or a machine. */
public record Actor(Long userId, String machineId) {

	public static Actor user(LoggedInUser user) {
		return new Actor(user.getId(), null);
	}

	public static Actor machine(String machineId) {
		return new Actor(null, machineId);
	}

}
