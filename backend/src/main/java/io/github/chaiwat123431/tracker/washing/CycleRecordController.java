package io.github.chaiwat123431.tracker.washing;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.error.ApiException;
import io.github.chaiwat123431.tracker.machine.CycleResult;
import io.github.chaiwat123431.tracker.machine.LoggedInMachine;
import io.github.chaiwat123431.tracker.user.LoggedInUser;
import io.github.chaiwat123431.tracker.washing.CycleRecordService.Receipt;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
class CycleRecordController {

	private static final Logger log = LoggerFactory.getLogger(CycleRecordController.class);

	private final CycleRecordService service;

	CycleRecordController(CycleRecordService service) {
		this.service = service;
	}

	@PostMapping("/api/machine/cycle-records")
	ResponseEntity<ReceiptResponse> receive(@RequestBody Map<String, Object> json,
			@AuthenticationPrincipal LoggedInMachine machine) {
		try {
			Receipt receipt = service.receive(machine.id(), json);
			return ResponseEntity.status(receipt.isNew() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(new ReceiptResponse(receipt.record().getCycleId(), receipt.record().getWasherLoadId()));
		}
		catch (ApiException e) {
			// Refused records are not stored, so the log is the only trace of them.
			log.warn("Refused a cycle record from {}: {}", machine.id(), e.getCode());
			throw e;
		}
	}

	@GetMapping("/api/cycle-records/unmatched")
	List<UnmatchedResponse> unmatched() {
		return service.unmatched().stream().map(UnmatchedResponse::of).toList();
	}

	@PostMapping("/api/cycle-records/{cycleId}/review")
	UnmatchedResponse review(@PathVariable String cycleId, @Valid @RequestBody ReviewRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		return UnmatchedResponse.of(service.review(cycleId, request.reason(), user));
	}

	record ReviewRequest(@NotBlank @Size(max = 500) String reason) {
	}

	record ReceiptResponse(String cycleId, Long washerLoadId) {
	}

	record UnmatchedResponse(String cycleId, String machineId, Instant cycleStartedAt, CycleResult result,
			Object faultCode, Instant receivedAt, ReviewResponse review) {

		static UnmatchedResponse of(CycleRecord record) {
			return new UnmatchedResponse(record.getCycleId(), record.getMachineId(), record.getCycleStartedAt(),
					record.getResult(), record.getFaultCode(), record.getReceivedAt(),
					ReviewResponse.of(record));
		}

	}

	record ReviewResponse(Instant reviewedAt, String reviewedBy, String reason) {

		/** Null while nobody has reviewed the record. */
		static ReviewResponse of(CycleRecord record) {
			return record.isReviewed() ? new ReviewResponse(record.getReviewedAt(),
					record.getReviewedBy().getUsername(), record.getReviewReason()) : null;
		}

	}

}
