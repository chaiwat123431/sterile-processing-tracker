package io.github.chaiwat123431.tracker.user;

import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/** The user kept in the session, with the id that audit events refer to. */
public class LoggedInUser extends User {

	private final Long id;

	private final Role role;

	LoggedInUser(AppUser user, boolean enabled) {
		super(user.getUsername(), user.getPasswordHash(), enabled, true, true, true,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
		this.id = user.getId();
		this.role = user.getRole();
	}

	public Long getId() {
		return id;
	}

	public Role getRole() {
		return role;
	}

}
