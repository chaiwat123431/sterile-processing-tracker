package io.github.chaiwat123431.tracker.user;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.test.util.ReflectionTestUtils;

/** Saves real users for tests in other packages, because audit events refer to them. */
@Component
public class TestUsers {

	private final AppUserRepository users;

	TestUsers(AppUserRepository users) {
		this.users = users;
	}

	public LoggedInUser create(Role role) {
		return new LoggedInUser(users.save(new AppUser("user-" + UUID.randomUUID(), "unused", role, false)), true);
	}

	public LoggedInUser notInTheDatabase() {
		AppUser user = new AppUser("ghost", "unused", Role.SUPERVISOR, false);
		ReflectionTestUtils.setField(user, "id", -1L);
		return new LoggedInUser(user, true);
	}

}
