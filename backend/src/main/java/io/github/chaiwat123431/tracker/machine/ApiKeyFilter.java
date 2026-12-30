package io.github.chaiwat123431.tracker.machine;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

class ApiKeyFilter extends OncePerRequestFilter {

	private final MachineRepository machines;

	ApiKeyFilter(MachineRepository machines) {
		this.machines = machines;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String apiKey = request.getHeader("X-API-Key");
		if (apiKey != null) {
			machines.findByApiKeyHash(ApiKeys.hash(apiKey)).ifPresent(ApiKeyFilter::logIn);
		}
		// Without a valid key the request goes on and is refused by the access rule.
		chain.doFilter(request, response);
	}

	private static void logIn(Machine machine) {
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken
			.authenticated(new LoggedInMachine(machine.getId()), null, List.of()));
		SecurityContextHolder.setContext(context);
	}

}
