package io.github.chaiwat123431.tracker;

import static io.github.chaiwat123431.tracker.CsrfCookie.csrf;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.user.Role;
import io.github.chaiwat123431.tracker.user.TestUsers;

/** Short ways to call the API and to prepare machines, sets and loads. */
@Component
public class TestApi {

	private final MockMvc mockMvc;

	private final TestUsers users;

	private final TransactionTemplate transaction;

	TestApi(MockMvc mockMvc, TestUsers users, TransactionTemplate transaction) {
		this.mockMvc = mockMvc;
		this.users = users;
		this.transaction = transaction;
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

	public String sterilizer() throws Exception {
		String id = "ST-" + UUID.randomUUID().toString().substring(0, 20);
		post("/api/machines/sterilizers", users.create(Role.SUPERVISOR), """
				{"id": "%s"}""".formatted(id)).andExpect(status().isCreated());
		return id;
	}

	/** Washes a new set, so that it is in INSPECTION. */
	public String washedSet(LoggedInUser user) throws Exception {
		String barcode = set();
		wash(barcode, user);
		return barcode;
	}

	public String inspectedSet(LoggedInUser user) throws Exception {
		String barcode = set();
		washAndInspect(barcode, user);
		return barcode;
	}

	public void washAndInspect(String barcode, LoggedInUser user) throws Exception {
		wash(barcode, user);
		inspect(barcode, user, "PASS", null).andExpect(status().isOk());
	}

	private void wash(String barcode, LoggedInUser user) throws Exception {
		Washer washer = washer();
		startedWasherLoad(washer, user, barcode);
		long start = Instant.now().getEpochSecond();
		sendRecord(washer.apiKey(), """
				{"schemaVersion": 1, "cycleId": "%1$s-%2$d-1", "machineId": "%1$s", "programName": "Standard",
				 "startEpochS": %2$d, "a0": 4000.00, "result": "PASS", "faultCode": null}"""
			.formatted(washer.id(), start)).andExpect(status().isCreated());
	}

	public ResultActions inspect(String barcode, LoggedInUser user, String result, String reason) throws Exception {
		return post("/api/sets/" + barcode + "/inspection", user, """
				{"result": "%s", "version": %d, "reason": %s}""".formatted(result, versionOf(barcode, user),
				reason == null ? null : '"' + reason + '"'));
	}

	/** Creates an open sterilizer load with these sets and returns its path. */
	public String sterilizerLoad(String machineId, LoggedInUser user, String... barcodes) throws Exception {
		int id = read(post("/api/sterilizer-loads", user, """
				{"machineId": "%s"}""".formatted(machineId)).andExpect(status().isCreated()), "$.id");
		String path = "/api/sterilizer-loads/" + id;
		for (String barcode : barcodes) {
			scan(path, user, barcode).andExpect(status().isOk());
		}
		return path;
	}

	public ResultActions cycleResult(String loadPath, LoggedInUser user, String result) throws Exception {
		return post(loadPath + "/cycle-result", user, """
				{"result": "%s"}""".formatted(result));
	}

	/** Sterilizes these inspected sets with a cycle PASS and returns the path of the load. */
	public String storedLoad(String machineId, LoggedInUser user, String... barcodes) throws Exception {
		String load = sterilizerLoad(machineId, user, barcodes);
		start(load, user).andExpect(status().isOk());
		cycleResult(load, user, "PASS").andExpect(status().isOk());
		return load;
	}

	public ResultActions indicator(String loadPath, LoggedInUser user, String result) throws Exception {
		return post(loadPath + "/indicator-result", user, """
				{"result": "%s"}""".formatted(result));
	}

	public ResultActions issue(String barcode, LoggedInUser user, String caseReference) throws Exception {
		return post("/api/sets/" + barcode + "/issue", user, """
				{"caseReference": "%s", "version": %d}""".formatted(caseReference, versionOf(barcode, user)));
	}

	public ResultActions returnSet(String barcode, LoggedInUser user) throws Exception {
		return post("/api/sets/" + barcode + "/state", user, """
				{"state": "DECONTAMINATION", "version": %d, "reason": "Returned"}"""
			.formatted(versionOf(barcode, user)));
	}

	public int versionOf(String barcode, LoggedInUser user) throws Exception {
		return read(get("/api/sets/" + barcode, user), "$.version");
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

	/** Runs the second change after the first one has read its data, but before it commits. */
	public void assertConflict(Runnable first, Runnable second) {
		assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
			first.run();
			CompletableFuture.runAsync(second).join();
		})).isInstanceOf(OptimisticLockingFailureException.class);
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
