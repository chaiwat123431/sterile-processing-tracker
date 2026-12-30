package io.github.chaiwat123431.tracker.sterilizing;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.user.LoggedInUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@RestController
class IssueController {

	private final IssueService service;

	IssueController(IssueService service) {
		this.service = service;
	}

	@PostMapping("/api/sets/{barcode}/issue")
	IssueResponse issue(@PathVariable String barcode, @Valid @RequestBody IssueRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		IndicatorResult indicator = service.issue(barcode, request.caseReference(), request.version(), user);
		String warning = indicator == IndicatorResult.PENDING
				? "The biological indicator result is still pending. This load can still be recalled." : null;
		return new IssueResponse(barcode, request.caseReference(), indicator, warning);
	}

	// The strict format leaves no room for a patient name.
	record IssueRequest(@NotNull @Pattern(regexp = "CASE-[0-9]{4}",
			message = "must be CASE- and four digits, for example CASE-0001") String caseReference,
			@NotNull Long version) {
	}

	record IssueResponse(String barcode, String caseReference, IndicatorResult indicatorResult, String warning) {
	}

}
