package io.github.chaiwat123431.tracker.machine;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.chaiwat123431.tracker.user.LoggedInUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/machines")
class MachineController {

	private final MachineService service;

	MachineController(MachineService service) {
		this.service = service;
	}

	@PostMapping("/washers")
	@ResponseStatus(HttpStatus.CREATED)
	RegisteredWasherResponse registerWasher(@Valid @RequestBody RegisterRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		return new RegisteredWasherResponse(request.id(), service.registerWasher(request.id(), user));
	}

	@PostMapping("/sterilizers")
	@ResponseStatus(HttpStatus.CREATED)
	MachineResponse registerSterilizer(@Valid @RequestBody RegisterRequest request,
			@AuthenticationPrincipal LoggedInUser user) {
		service.registerSterilizer(request.id(), user);
		return new MachineResponse(request.id(), MachineType.STERILIZER);
	}

	@GetMapping
	List<MachineResponse> list() {
		return service.list().stream().map(machine -> new MachineResponse(machine.getId(), machine.getType())).toList();
	}

	record RegisterRequest(@NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,31}",
			message = "must be 1 to 31 letters, digits or hyphens") String id) {
	}

	record RegisteredWasherResponse(String id, String apiKey) {
	}

	record MachineResponse(String id, MachineType type) {
	}

}
