package io.github.chaiwat123431.tracker.machine;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import io.github.chaiwat123431.tracker.error.ApiException;

/** Security for requests sent by machines. They never use the browser login. */
@Configuration
class MachineSecurityConfig {

	@Bean
	@Order(1)
	SecurityFilterChain machineSecurityFilterChain(HttpSecurity http, MachineRepository machines,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
		ApiException invalidKey = new ApiException(HttpStatus.UNAUTHORIZED, "API_KEY_INVALID",
				"The API key is missing or wrong.");

		http.securityMatcher("/api/machine/**");
		http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated());
		http.addFilterBefore(new ApiKeyFilter(machines), AuthorizationFilter.class);
		http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
		// CSRF abuses cookies that a browser sends by itself. An API key is never sent that way.
		http.csrf(csrf -> csrf.disable());
		http.exceptionHandling(handling -> handling.authenticationEntryPoint(
				(request, response, e) -> errors.resolveException(request, response, null, invalidKey)));
		return http.build();
	}

}
