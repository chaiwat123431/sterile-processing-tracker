package io.github.chaiwat123431.tracker.instrumentset;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.audit.AuditAction;
import io.github.chaiwat123431.tracker.audit.AuditEvent;
import io.github.chaiwat123431.tracker.instrumentset.InstrumentSetService.SetDetails;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/sets")
class InstrumentSetController {

	private final InstrumentSetService service;

	InstrumentSetController(InstrumentSetService service) {
		this.service = service;
	}

	@PostMapping
	ResponseEntity<DetailResponse> register(@Valid @RequestBody RegisterRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		SetDetails details = service.register(request.barcode(), request.name(), user);
		return ResponseEntity.created(URI.create("/api/sets/" + request.barcode())).body(DetailResponse.of(details));
	}

	@GetMapping
	List<SetResponse> list() {
		return service.list().stream().map(SetResponse::of).toList();
	}

	@GetMapping("/{barcode}")
	DetailResponse details(@PathVariable String barcode) {
		return DetailResponse.of(service.details(barcode));
	}

	@GetMapping("/{barcode}/history")
	List<HistoryResponse> history(@PathVariable String barcode) {
		return service.history(barcode).stream().map(HistoryResponse::of).toList();
	}

	@PostMapping("/{barcode}/state")
	DetailResponse changeState(@PathVariable String barcode, @Valid @RequestBody ChangeStateRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		return DetailResponse
			.of(service.changeState(barcode, request.state(), request.version(), request.reason(), user));
	}

	@PostMapping("/{barcode}/inspection")
	DetailResponse inspect(@PathVariable String barcode, @Valid @RequestBody InspectionRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		return DetailResponse
			.of(service.inspect(barcode, request.result(), request.version(), request.reason(), user));
	}

	record RegisterRequest(
			@NotNull @Pattern(regexp = "[A-Z0-9-]{1,40}",
					message = "must be 1 to 40 capital letters, digits or hyphens") String barcode,
			@NotBlank @Size(max = 100) String name) {
	}

	record ChangeStateRequest(@NotNull SetState state, @NotNull Long version, @Size(max = 500) String reason) {
	}

	record InspectionRequest(@NotNull InspectionResult result, @NotNull Long version,
			@Size(max = 500) String reason) {
	}

	record SetResponse(String barcode, String name, SetState state, long version) {

		static SetResponse of(InstrumentSet set) {
			return new SetResponse(set.getBarcode(), set.getName(), set.getState(), set.getVersion());
		}

	}

	record DetailResponse(String barcode, String name, SetState state, long version, List<RoundResponse> rounds) {

		static DetailResponse of(SetDetails details) {
			InstrumentSet set = details.set();
			List<RoundResponse> rounds = details.rounds()
				.stream()
				.map(RoundResponse::of)
				.toList();
			return new DetailResponse(set.getBarcode(), set.getName(), set.getState(), set.getVersion(), rounds);
		}

	}

	record RoundResponse(int number, Instant startedAt, Long washerLoadId, InspectionResult inspectionResult,
			Long sterilizerLoadId, String caseReference, Instant usedAt) {

		static RoundResponse of(ReprocessingRound round) {
			return new RoundResponse(round.getRoundNumber(), round.getStartedAt(), round.getLoadId(LoadType.WASHER),
					round.getInspectionResult(), round.getLoadId(LoadType.STERILIZER), round.getCaseReference(),
					round.getUsedAt());
		}

	}

	record HistoryResponse(Instant occurredAt, String user, String machine, AuditAction action,
			Map<String, Object> before, Map<String, Object> after, String reason) {

		static HistoryResponse of(AuditEvent event) {
			return new HistoryResponse(event.getOccurredAt(), event.getUsername(), event.getMachineId(),
					event.getAction(), event.getBeforeState(), event.getAfterState(), event.getReason());
		}

	}

}
