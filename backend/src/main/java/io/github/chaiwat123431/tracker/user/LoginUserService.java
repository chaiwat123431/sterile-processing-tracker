package io.github.chaiwat123431.tracker.user;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
class LoginUserService implements UserDetailsService {

	private final AppUserRepository users;

	private final boolean demoProfile;

	LoginUserService(AppUserRepository users, Environment environment) {
		this.users = users;
		this.demoProfile = environment.acceptsProfiles(Profiles.of("demo"));
	}

	@Override
	public LoggedInUser loadUserByUsername(String username) {
		AppUser user = users.findByUsername(username)
			.orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
		// Demo rows survive in the database after the profile is switched off.
		boolean enabled = demoProfile || !user.isDemo();
		return new LoggedInUser(user, enabled);
	}

}
