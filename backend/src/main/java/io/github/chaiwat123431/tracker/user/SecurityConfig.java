package io.github.chaiwat123431.tracker.user;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.DispatcherType;

@Configuration
@EnableMethodSecurity
class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
		http.authorizeHttpRequests(requests -> requests
			.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
			.requestMatchers("/actuator/health").permitAll()
			.anyRequest().authenticated());

		// The login filter answers before the rules above, so login needs no permitAll.
		http.formLogin(login -> login
			.loginProcessingUrl("/api/auth/login")
			.successHandler((request, response, user) -> response.setStatus(HttpStatus.NO_CONTENT.value()))
			.failureHandler((request, response, e) -> errors.resolveException(request, response, null, e)));
		http.logout(logout -> logout
			.logoutUrl("/api/auth/logout")
			.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

		// JavaScript has to read this cookie, so it cannot be HttpOnly.
		CookieCsrfTokenRepository csrfCookie = CookieCsrfTokenRepository.withHttpOnlyFalse();
		csrfCookie.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
		http.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfCookie));

		// Security errors go through ApiExceptionHandler, so all errors look the same.
		http.exceptionHandling(handling -> handling
			.authenticationEntryPoint((request, response, e) -> errors.resolveException(request, response, null, e))
			.accessDeniedHandler((request, response, e) -> errors.resolveException(request, response, null, e)));

		// It would create a session for every anonymous request, to redirect after login.
		http.requestCache(cache -> cache.disable());

		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
