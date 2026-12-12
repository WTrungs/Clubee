package com.clubee.server.modules.attendance.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.attendance.dto.CancelSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesResponse;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionScopeOptionResponse;
import com.clubee.server.modules.attendance.dto.SessionSummaryResponse;
import com.clubee.server.modules.attendance.dto.UpdateSessionRequest;
import com.clubee.server.modules.attendance.service.SessionService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class SessionController {

	private final SessionService sessionService;

	@GetMapping("/session-scopes")
	List<SessionScopeOptionResponse> scopes(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId) {
		return sessionService.scopes(clubId, user.id());
	}

	@GetMapping("/sessions")
	PageResponse<SessionSummaryResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestParam(defaultValue = "UPCOMING") String when,
			@RequestParam(required = false) String scopeType,
			@RequestParam(required = false) UUID departmentId,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return sessionService.list(clubId, user.id(), when, scopeType, departmentId, q, page, size);
	}

	@PostMapping("/sessions")
	@ResponseStatus(HttpStatus.CREATED)
	SessionDetailResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestBody CreateSessionRequest request) {
		return sessionService.create(clubId, user.id(), request);
	}

	@PostMapping("/session-series")
	@ResponseStatus(HttpStatus.CREATED)
	CreateSessionSeriesResponse createSeries(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@RequestBody CreateSessionSeriesRequest request) {
		return sessionService.createSeries(clubId, user.id(), request);
	}

	@GetMapping("/sessions/{sessionId}")
	SessionDetailResponse get(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId) {
		return sessionService.get(clubId, sessionId, user.id());
	}

	@PatchMapping("/sessions/{sessionId}")
	SessionDetailResponse update(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestBody UpdateSessionRequest request) {
		return sessionService.update(clubId, sessionId, user.id(), request);
	}

	@PostMapping("/sessions/{sessionId}/cancellation")
	SessionDetailResponse cancel(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID sessionId,
			@RequestBody CancelSessionRequest request) {
		return sessionService.cancel(clubId, sessionId, user.id(), request);
	}

}
