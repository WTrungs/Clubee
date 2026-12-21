package com.clubee.server.modules.event.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.EventRegistrationRowResponse;
import com.clubee.server.modules.event.dto.MyEventRegistrationResponse;
import com.clubee.server.modules.event.service.EventRegistrationService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/events/{eventId}/registrations")
@RequiredArgsConstructor
public class EventRegistrationController {

	private final EventRegistrationService registrationService;

	@GetMapping
	PageResponse<EventRegistrationRowResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return registrationService.list(clubId, eventId, user.id(), q, status, page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	MyEventRegistrationResponse register(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return registrationService.register(clubId, eventId, user.id());
	}

	@PostMapping("/{registrationId}/cancellation")
	MyEventRegistrationResponse cancel(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID registrationId) {
		return registrationService.cancel(clubId, eventId, registrationId, user.id());
	}

	@PostMapping("/{registrationId}/reconfirmation")
	MyEventRegistrationResponse reconfirm(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID registrationId) {
		return registrationService.reconfirm(clubId, eventId, registrationId, user.id());
	}

}
