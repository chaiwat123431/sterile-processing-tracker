package io.github.chaiwat123431.tracker;

import static io.github.chaiwat123431.tracker.CsrfCookie.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.jayway.jsonpath.JsonPath;

import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

/** Short ways to call the API and to prepare machines, sets and loads. */
@Component
public class TestApi {

	private final MockMvc mockMvc;

	private final TestUsers users;

	TestApi(MockMvc mockMvc, TestUsers users) {
		this.mockMvc = mockMvc;
		this.users = users;
	}

	public record Washer(String id, String apiKey) {
	}

	public ResultActions get(String path, LoggedInUser user) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders.get(path).with(user(user)));
	}

	public ResultActions post(String path, LoggedInUser user, String json) throws Exception {
		return send(HttpMethod.POST, path, user, json);
	}

	public ResultActions delete(String path, LoggedInUser user) throws Exception {
		return send(HttpMethod.DELETE, path, user, "");
	}

	public ResultActions sendRecord(String apiKey, String json) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders.post("/api/machine/cycle-records")
			.header("X-API-Key", apiKey)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	public Washer washer() throws Exception {
		String id = "WD-" + UUID.randomUUID().toString().substring(0, 20);
		String apiKey = read(post("/api/machines/washers", users.create(Role.SUPERVISOR), """
				{"id": "%s"}""".formatted(id)).andExpect(status().isCreated()), "$.apiKey");
		return new Washer(id, apiKey);
	}

	public String set() throws Exception {
		String barcode = "SET-" + UUID.randomUUID().toString().toUpperCase().substring(0, 30);
		post("/api/sets", users.create(Role.SUPERVISOR), """
				{"barcode": "%s", "name": "Basic set"}""".formatted(barcode)).andExpect(status().isCreated());
		return barcode;
	}

	/** Creates an open washer load with these sets and returns its path. */
	public String washerLoad(Washer washer, LoggedInUser user, String... barcodes) throws Exception {
		int id = read(post("/api/washer-loads", user, """
				{"machineId": "%s"}""".formatted(washer.id())).andExpect(status().isCreated()), "$.id");
		String path = "/api/washer-loads/" + id;
		for (String barcode : barcodes) {
			scan(path, user, barcode).andExpect(status().isOk());
		}
		return path;
	}

	public String startedWasherLoad(Washer washer, LoggedInUser user, String... barcodes) throws Exception {
		String path = washerLoad(washer, user, barcodes);
		start(path, user).andExpect(status().isOk());
		return path;
	}

	public ResultActions scan(String loadPath, LoggedInUser user, String barcode) throws Exception {
		return post(loadPath + "/sets", user, """
				{"barcode": "%s"}""".formatted(barcode));
	}

	public ResultActions start(String loadPath, LoggedInUser user) throws Exception {
		int version = read(get(loadPath, user), "$.version");
		return post(loadPath + "/start", user, """
				{"version": %d}""".formatted(version));
	}

	public String stateOf(String barcode, LoggedInUser user) throws Exception {
		return read(get("/api/sets/" + barcode, user), "$.state");
	}

	public static <T> T read(ResultActions result, String jsonPath) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), jsonPath);
	}

	/** Sends both requests at the same moment and returns their status codes. */
	public static List<Integer> together(Callable<ResultActions> first, Callable<ResultActions> second)
			throws Exception {
		CyclicBarrier bothReady = new CyclicBarrier(2);
		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			List<Future<Integer>> results = List.of(threads.submit(() -> statusOf(first, bothReady)),
					threads.submit(() -> statusOf(second, bothReady)));
			return List.of(results.get(0).get(), results.get(1).get());
		}
	}

	private static int statusOf(Callable<ResultActions> request, CyclicBarrier bothReady) throws Exception {
		bothReady.await();
		return request.call().andReturn().getResponse().getStatus();
	}

	private ResultActions send(HttpMethod method, String path, LoggedInUser user, String json) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders.request(method, path)
			.with(user(user))
			.with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

}
