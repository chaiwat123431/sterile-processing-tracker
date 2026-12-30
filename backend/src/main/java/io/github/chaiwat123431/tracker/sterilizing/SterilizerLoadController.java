package io.github.chaiwat123431.tracker.sterilizing;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.instrumentset.SetSummary;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import io.github.chaiwat123431.tracker.sterilizing.SterilizerLoadService.LoadDetails;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/sterilizer-loads")
class SterilizerLoadController {

	private final SterilizerLoadService service;

	SterilizerLoadController(SterilizerLoadService service) {
		this.service = service;
	}

	@PostMapping
	ResponseEntity<DetailResponse> create(@Valid @RequestBody CreateRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		Long id = service.create(request.machineId(), user);
		return ResponseEntity.created(URI.create("/api/sterilizer-loads/" + id)).body(details(id));
	}

	@GetMapping
	List<LoadResponse> list() {
		return service.list().stream().map(LoadResponse::of).toList();
	}

	// The changes below read the load again afterwards, because its version is
	// only raised when their transaction commits.

	@GetMapping("/{id}")
	DetailResponse details(@PathVariable Long id) {
		return DetailResponse.of(service.details(id));
	}

	@PostMapping("/{id}/sets")
	DetailResponse addSet(@PathVariable Long id, @Valid @RequestBody AddSetRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.addSet(id, request.barcode(), user);
		return details(id);
	}

	@DeleteMapping("/{id}/sets/{barcode}")
	DetailResponse removeSet(@PathVariable Long id, @PathVariable String barcode,
			@AuthenticationPrincipal LoggedInUser user) {
		service.removeSet(id, barcode, user);
		return details(id);
	}

	@PostMapping("/{id}/start")
	DetailResponse start(@PathVariable Long id, @Valid @RequestBody StartRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.start(id, request.version(), user);
		return details(id);
	}

	@PostMapping("/{id}/cycle-result")
	DetailResponse finish(@PathVariable Long id, @Valid @RequestBody CycleResultRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.finish(id, request.result(), user);
		return details(id);
	}

	record CreateRequest(@NotBlank String machineId) {
	}

	record AddSetRequest(@NotBlank String barcode) {
	}

	record StartRequest(@NotNull Long version) {
	}

	record CycleResultRequest(@NotNull CycleResult result) {
	}

	record LoadResponse(Long id, String machineId, SterilizerLoadStatus status, IndicatorResult indicatorResult,
			Instant startedAt, Instant recalledAt, long version) {

		static LoadResponse of(SterilizerLoad load) {
			return new LoadResponse(load.getId(), load.getMachineId(), load.getStatus(), load.getIndicatorResult(),
					load.getStartedAt(), load.getRecalledAt(), load.getVersion());
		}

	}

	record DetailResponse(Long id, String machineId, SterilizerLoadStatus status, IndicatorResult indicatorResult,
			Instant startedAt, Instant recalledAt, long version, List<SetSummary> sets) {

		static DetailResponse of(LoadDetails details) {
			SterilizerLoad load = details.load();
			return new DetailResponse(load.getId(), load.getMachineId(), load.getStatus(), load.getIndicatorResult(),
					load.getStartedAt(), load.getRecalledAt(), load.getVersion(), details.sets());
		}

	}

}
