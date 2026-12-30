package io.github.chaiwat123431.tracker.user;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
@Profile("demo")
class DemoUsers implements ApplicationRunner {

	private final AppUserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final String password;

	DemoUsers(AppUserRepository users, PasswordEncoder passwordEncoder, @Value("${demo.password}") String password) {
		Assert.hasText(password, "DEMO_PASSWORD must not be empty");
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		save("demo-technician", Role.TECHNICIAN);
		save("demo-supervisor", Role.SUPERVISOR);
	}

	private void save(String username, Role role) {
		String hash = passwordEncoder.encode(password);
		AppUser user = users.findByUsername(username).orElseGet(() -> new AppUser(username, hash, role, true));
		// The password may have changed since the last start.
		user.setPasswordHash(hash);
		users.save(user);
	}

}
