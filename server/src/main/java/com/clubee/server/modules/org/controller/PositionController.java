package com.clubee.server.modules.org.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.org.dto.AssignableRoleResponse;
import com.clubee.server.modules.org.dto.CreatePositionRequest;
import com.clubee.server.modules.org.dto.PositionCandidateResponse;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.dto.RevokePositionRequest;
import com.clubee.server.modules.org.service.PositionQueryService;
import com.clubee.server.modules.org.service.PositionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
public class PositionController {
	private final PositionService service;
	private final PositionQueryService queries;
	private final com.clubee.server.modules.org.service.PersonnelHistoryService history;

	@GetMapping("/personnel-changes")
	com.clubee.server.modules.org.dto.PersonnelChangeListResponse history(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestParam(required = false) UUID termId, @RequestParam(required = false) String kind, @RequestParam(required = false) UUID userId,
			@RequestParam(required = false) java.time.LocalDate from, @RequestParam(required = false) java.time.LocalDate to,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return history.list(clubId, user.id(), termId, kind, userId, from, to, page, size);
	}

	@GetMapping("/positions")
	PageResponse<PositionResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestParam(required = false) UUID roleId, @RequestParam(required = false) UUID termId, @RequestParam(required = false) String scopeType,
			@RequestParam(required = false) UUID scopeId, @RequestParam(required = false) UUID userId,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "CURRENT") String holding,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
		return queries.list(clubId, user.id(), roleId, termId, scopeType, scopeId, userId, q, holding, page, size);
	}

	@PostMapping("/positions")
	@ResponseStatus(HttpStatus.CREATED)
	PositionResponse assign(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId, @Valid @RequestBody CreatePositionRequest request) {
		return service.assign(clubId, user.id(), request);
	}

	@GetMapping("/assignable-roles")
	List<AssignableRoleResponse> assignable(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return service.assignable(clubId, user.id());
	}

	@GetMapping("/position-candidates")
	List<PositionCandidateResponse> candidates(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@RequestParam String role, @RequestParam(required = false) UUID roleId, @RequestParam UUID scopeId) {
		return service.candidates(clubId, user.id(), role, roleId, scopeId);
	}

	@PostMapping("/positions/{positionId}/revocation")
	PositionResponse revoke(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID positionId, @Valid @RequestBody RevokePositionRequest request) {
		return service.revoke(clubId, user.id(), positionId, request);
	}
}
