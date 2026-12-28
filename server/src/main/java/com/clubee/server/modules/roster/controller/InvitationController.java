package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.CreateInvitationRequest;
import com.clubee.server.modules.roster.dto.InvitationPreviewResponse;
import com.clubee.server.modules.roster.dto.InvitationResponse;
import com.clubee.server.modules.roster.dto.VersionRequest;
import com.clubee.server.modules.roster.service.InvitationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InvitationController {

	private final InvitationService service;

	@GetMapping("/clubs/{clubId}/invitations")
	PageResponse<InvitationResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return service.list(clubId, user.id(), status, page, size);
	}

	@PostMapping("/clubs/{clubId}/invitations")
	@ResponseStatus(HttpStatus.CREATED)
	InvitationResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestBody CreateInvitationRequest request) {
		return service.create(clubId, user.id(), request);
	}

	@PostMapping("/clubs/{clubId}/invitations/{invitationId}/revocation")
	InvitationResponse revoke(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String invitationId, @RequestBody VersionRequest request) {
		return service.revoke(clubId, user.id(), invitationId, request);
	}

	@GetMapping("/invitations/{token}")
	InvitationPreviewResponse preview(@AuthenticationPrincipal CurrentUser user, @PathVariable String token) {
		return service.preview(token, user.id());
	}

}
