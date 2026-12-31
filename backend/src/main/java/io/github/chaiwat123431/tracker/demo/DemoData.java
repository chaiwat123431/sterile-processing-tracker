package io.github.chaiwat123431.tracker.demo;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fills an empty demo with invented sets in different states. It uses the REST API, so
 * the data follows the same rules and has the same history as real work.
 */
@Component
@Profile("demo")
class DemoData {

	private static final String STERILIZER = "ST-DEMO-01";

	private final Environment environment;

	private final String password;

	private final String washer;

	DemoData(Environment environment, @Value("${demo.password}") String password,
			@Value("${demo.washer}") String washer) {
		this.environment = environment;
		this.password = password;
		this.washer = washer;
	}

	// Ready means that the demo users exist, because runners finish before this event.
	@EventListener(ApplicationReadyEvent.class)
	void create() {
		String port = environment.getProperty("local.server.port");
		if (port == null) {
			// Tests without a web server.
			return;
		}
		String baseUrl = "http://localhost:" + port;
		DemoApi supervisor = new DemoApi(baseUrl, "demo-supervisor", password);
		boolean exists = supervisor.list("/api/machines").stream().anyMatch(machine -> machine.get("id").equals(washer));
		if (!exists) {
			fill(supervisor, new DemoApi(baseUrl, "demo-technician", password));
		}
	}

	private void fill(DemoApi supervisor, DemoApi technician) {
		String apiKey = (String) supervisor.post("/api/machines/washers", Map.of("id", washer)).get("apiKey");
		supervisor.post("/api/machines/sterilizers", Map.of("id", STERILIZER));

		register(supervisor, "DEMO-01", "Basic set A");
		register(supervisor, "DEMO-02", "Basic set B");
		register(supervisor, "DEMO-03", "Suture set");
		register(supervisor, "DEMO-04", "Dressing set");
		register(supervisor, "DEMO-05", "Hand surgery set");
		register(supervisor, "DEMO-06", "Small bone set");
		register(supervisor, "DEMO-07", "Laparoscopy set");
		register(supervisor, "DEMO-08", "Eye set");

		startLoad(technician, "/api/washer-loads", washer,
				List.of("DEMO-01", "DEMO-02", "DEMO-03", "DEMO-04", "DEMO-05", "DEMO-06"));
		long now = Instant.now().getEpochSecond();
		technician.sendCycleRecord(apiKey, cycleRecord(now, "PASS", null));

		for (String barcode : List.of("DEMO-01", "DEMO-02", "DEMO-03", "DEMO-04", "DEMO-05")) {
			change(technician, barcode, "inspection", Map.of("result", "PASS"));
		}

		String load = startLoad(technician, "/api/sterilizer-loads", STERILIZER,
				List.of("DEMO-01", "DEMO-02", "DEMO-03", "DEMO-04"));
		technician.post(load + "/cycle-result", Map.of("result", "PASS"));

		change(technician, "DEMO-03", "issue", Map.of("caseReference", "CASE-0001"));
		change(technician, "DEMO-04", "issue", Map.of("caseReference", "CASE-0002"));
		change(technician, "DEMO-04", "state", Map.of("state", "DECONTAMINATION"));

		// Too old for any load, so it is shown as unmatched.
		technician.sendCycleRecord(apiKey, cycleRecord(now - 3600, "FAIL", "DOOR_OPENED"));
	}

	private void register(DemoApi supervisor, String barcode, String name) {
		supervisor.post("/api/sets", Map.of("barcode", barcode, "name", name));
	}

	/** Returns the path of the started load. */
	private String startLoad(DemoApi technician, String loadsPath, String machineId, List<String> barcodes) {
		String path = loadsPath + "/" + technician.post(loadsPath, Map.of("machineId", machineId)).get("id");
		for (String barcode : barcodes) {
			technician.post(path + "/sets", Map.of("barcode", barcode));
		}
		technician.post(path + "/start", Map.of("version", technician.get(path).get("version")));
		return path;
	}

	private void change(DemoApi technician, String barcode, String action, Map<String, Object> values) {
		String path = "/api/sets/" + barcode;
		Map<String, Object> body = new HashMap<>(values);
		body.put("version", technician.get(path).get("version"));
		technician.post(path + "/" + action, body);
	}

	private Map<String, Object> cycleRecord(long start, String result, String faultCode) {
		Map<String, Object> record = new HashMap<>();
		record.put("schemaVersion", 1);
		record.put("cycleId", washer + "-" + start + "-1");
		record.put("machineId", washer);
		record.put("programName", "Standard");
		record.put("startEpochS", start);
		record.put("a0", 4000.0);
		record.put("result", result);
		record.put("faultCode", faultCode);
		return record;
	}

}
