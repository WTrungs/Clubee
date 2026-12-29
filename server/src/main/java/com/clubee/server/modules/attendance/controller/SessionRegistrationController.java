package com.clubee.server.modules.attendance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionRegistrationRowResponse;
import com.clubee.server.modules.attendance.service.SessionRegistrationService;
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
@RequestMapping("/clubs/{clubId}/sessions/{sessionId}/registrations")
@RequiredArgsConstructor
public class SessionRegistrationController {

	private final SessionRegistrationService registrationService;

	@GetMapping
	PageResponse<SessionRegistrationRowResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return registrationService.list(clubId, sessionId, user.id(), q, page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	SessionDetailResponse register(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId) {
		return registrationService.register(clubId, sessionId, user.id());
	}

	@PostMapping("/{registrationId}/cancellation")
	SessionDetailResponse cancel(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@PathVariable UUID registrationId) {
		return registrationService.cancel(clubId, sessionId, registrationId, user.id());
	}

}
