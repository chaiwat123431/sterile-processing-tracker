package io.github.chaiwat123431.tracker.demo;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/** One logged-in user of the REST API, with the same cookies as a browser. */
class DemoApi {

	private static final ParameterizedTypeReference<Map<String, Object>> OBJECT = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
	};

	private final CookieManager cookies = new CookieManager();

	private final RestClient client;

	DemoApi(String baseUrl, String username, String password) {
		HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
		this.client = RestClient.builder()
			.baseUrl(baseUrl)
			.requestFactory(new JdkClientHttpRequestFactory(http))
			.build();
		logIn(username, password);
	}

	Map<String, Object> get(String path) {
		return client.get().uri(path).retrieve().body(OBJECT);
	}

	List<Map<String, Object>> list(String path) {
		return client.get().uri(path).retrieve().body(LIST);
	}

	Map<String, Object> post(String path, Map<String, Object> body) {
		return client.post()
			.uri(path)
			.header("X-XSRF-TOKEN", csrfToken())
			.contentType(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.body(OBJECT);
	}

	void sendCycleRecord(String apiKey, Map<String, Object> record) {
		client.post()
			.uri("/api/machine/cycle-records")
			.header("X-API-Key", apiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.body(record)
			.retrieve()
			.toBodilessEntity();
	}

	private void logIn(String username, String password) {
		// The answer is a 401, but it brings the first CSRF cookie.
		client.get().uri("/api/auth/me").exchange((request, response) -> null);
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("username", username);
		form.add("password", password);
		client.post()
			.uri("/api/auth/login")
			.header("X-XSRF-TOKEN", csrfToken())
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve()
			.toBodilessEntity();
		// Login changed the token.
		get("/api/auth/me");
	}

	private String csrfToken() {
		return cookies.getCookieStore()
			.getCookies()
			.stream()
			.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
			.map(HttpCookie::getValue)
			.findFirst()
			.orElseThrow();
	}

}
