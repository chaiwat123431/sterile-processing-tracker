package io.github.chaiwat123431.tracker.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CurrentUserController {

	record CurrentUserResponse(String username, Role role) {
	}

	@GetMapping("/api/auth/me")
	CurrentUserResponse currentUser(@AuthenticationPrincipal LoggedInUser user) {
		return new CurrentUserResponse(user.getUsername(), user.getRole());
	}

}
