package io.github.chaiwat123431.tracker.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.chaiwat123431.tracker.TestcontainersConfiguration;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
// The test helper TestApi is found by the component scan and needs MockMvc.
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("demo")
class DemoDataTest {

	private static final String PASSWORD = UUID.randomUUID().toString();

	@Autowired
	private DemoData demoData;

	@LocalServerPort
	private int port;

	private DemoApi technician;

	@DynamicPropertySource
	static void demoPassword(DynamicPropertyRegistry registry) {
		registry.add("demo.password", () -> PASSWORD);
	}

	@BeforeEach
	void logIn() {
		technician = new DemoApi("http://localhost:" + port, "demo-technician", PASSWORD);
	}

	@Test
	void showsSetsInDifferentStatesAndIsCreatedOnce() {
		demoData.create();

		assertThat(technician.list("/api/sets")).hasSize(8);
		assertThat(stateOf("DEMO-01")).isEqualTo("STORAGE");
		assertThat(stateOf("DEMO-03")).isEqualTo("IN_USE");
		assertThat(stateOf("DEMO-04")).isEqualTo("DECONTAMINATION");
		assertThat(stateOf("DEMO-06")).isEqualTo("INSPECTION");
		assertThat(technician.list("/api/cycle-records/unmatched")).hasSize(1);
	}

	@Test
	void demoWasherFinishesAStartedLoad() throws InterruptedException {
		String load = "/api/washer-loads/"
				+ technician.post("/api/washer-loads", Map.of("machineId", "WD-DEMO-01")).get("id");
		technician.post(load + "/sets", Map.of("barcode", "DEMO-08"));
		technician.post(load + "/start", Map.of("version", technician.get(load).get("version")));
		assertThat(stateOf("DEMO-08")).isEqualTo("WASHING");

		Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
		while (stateOf("DEMO-08").equals("WASHING") && Instant.now().isBefore(deadline)) {
			Thread.sleep(200);
		}
		assertThat(List.of(technician.get(load).get("status"), stateOf("DEMO-08")))
			.isEqualTo(List.of("PASSED", "INSPECTION"));
	}

	private Object stateOf(String barcode) {
		return technician.get("/api/sets/" + barcode).get("state");
	}

}
