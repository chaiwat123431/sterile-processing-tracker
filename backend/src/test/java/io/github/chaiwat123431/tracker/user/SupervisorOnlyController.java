package io.github.chaiwat123431.tracker.user;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exists only in the tests, to check the role rule on its own. */
@RestController
class SupervisorOnlyController {

	@GetMapping("/test/supervisor-only")
	@PreAuthorize("hasRole('SUPERVISOR')")
	String supervisorOnly() {
		return "ok";
	}

}
