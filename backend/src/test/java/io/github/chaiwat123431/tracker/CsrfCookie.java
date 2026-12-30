package io.github.chaiwat123431.tracker;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import jakarta.servlet.http.Cookie;

/**
 * Sends the CSRF token as cookie and header, like the browser does. Spring's own csrf()
 * replaces the token repository for all later tests, so they would not test our setup.
 */
public final class CsrfCookie {

	private static final String TOKEN = "test-token";

	private CsrfCookie() {
	}

	public static RequestPostProcessor csrf() {
		return request -> {
			request.setCookies(new Cookie("XSRF-TOKEN", TOKEN));
			request.addHeader("X-XSRF-TOKEN", TOKEN);
			return request;
		};
	}

}
