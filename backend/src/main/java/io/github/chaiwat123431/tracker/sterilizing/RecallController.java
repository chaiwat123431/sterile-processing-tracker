package io.github.chaiwat123431.tracker.sterilizing;

import java.time.Instant;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.instrumentset.RecallCategory;
import io.github.chaiwat123431.tracker.instrumentset.RecalledSetDetails;
import io.github.chaiwat123431.tracker.sterilizing.RecallService.RecallReport;
import io.github.chaiwat123431.tracker.sterilizing.SterilizerLoadController.LoadResponse;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/sterilizer-loads/{id}")
class RecallController {

	private final RecallService service;

	private final SterilizerLoadService loadService;

	RecallController(RecallService service, SterilizerLoadService loadService) {
		this.service = service;
		this.loadService = loadService;
	}

	@PostMapping("/indicator-result")
	LoadResponse recordIndicator(@PathVariable Long id, @Valid @RequestBody IndicatorRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.recordIndicator(id, request.result(), user);
		return LoadResponse.of(loadService.details(id).load());
	}

	@PostMapping("/recall")
	ReportResponse recall(@PathVariable Long id, @Valid @RequestBody RecallRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.recallByHand(id, request.reason(), user);
		return report(id);
	}

	@GetMapping("/recall")
	ReportResponse report(@PathVariable Long id) {
		return ReportResponse.of(service.report(id));
	}

	record IndicatorRequest(@NotNull IndicatorResult result) {
	}

	record RecallRequest(@NotBlank @Size(max = 500) String reason) {
	}

	record ReportResponse(Long loadId, String machineId, Instant startedAt, IndicatorResult indicatorResult,
			Instant recalledAt, String reason, Counts counts, List<RecalledSetDetails> sets,
			List<LoadResponse> loadsToReview) {

		static ReportResponse of(RecallReport report) {
			SterilizerLoad load = report.load();
			return new ReportResponse(load.getId(), load.getMachineId(), load.getStartedAt(),
					load.getIndicatorResult(), load.getRecalledAt(), load.getRecallReason(), Counts.of(report.sets()),
					report.sets(), report.loadsToReview().stream().map(LoadResponse::of).toList());
		}

	}

	record Counts(long inUse, long usedAndReturned, long quarantined, long returnedUnused) {

		static Counts of(List<RecalledSetDetails> sets) {
			return new Counts(count(sets, RecallCategory.IN_USE), count(sets, RecallCategory.USED_AND_RETURNED),
					count(sets, RecallCategory.QUARANTINED), count(sets, RecallCategory.RETURNED_UNUSED));
		}

		private static long count(List<RecalledSetDetails> sets, RecallCategory category) {
			return sets.stream().filter(set -> set.category() == category).count();
		}

	}

}
