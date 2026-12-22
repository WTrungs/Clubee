package com.clubee.server.modules.event.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.CoHostDecisionRequest;
import com.clubee.server.modules.event.dto.CoHostResponse;
import com.clubee.server.modules.event.dto.InviteCoHostRequest;
import com.clubee.server.modules.event.dto.RemoveCoHostRequest;
import com.clubee.server.modules.event.dto.SharedEventResponse;
import com.clubee.server.modules.event.service.EventCoHostService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class EventCoHostController {

	private final EventCoHostService coHostService;

	@GetMapping("/events/{eventId}/co-hosts")
	List<CoHostResponse> listCoHosts(
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@AuthenticationPrincipal CurrentUser user) {
		return coHostService.listCoHosts(clubId, eventId, user.id());
	}

	@PostMapping("/events/{eventId}/co-hosts")
	@ResponseStatus(HttpStatus.CREATED)
	CoHostResponse invite(
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody(required = false) InviteCoHostRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return coHostService.invite(clubId, eventId, user.id(), request);
	}

	@PostMapping("/events/{eventId}/co-hosts/{coHostId}/removal")
	CoHostResponse remove(
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID coHostId,
			@RequestBody(required = false) RemoveCoHostRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return coHostService.remove(clubId, eventId, coHostId, user.id(), request);
	}

	@GetMapping("/co-host-invitations")
	List<SharedEventResponse> listInvitations(
			@PathVariable UUID clubId,
			@AuthenticationPrincipal CurrentUser user) {
		return coHostService.listInvitations(clubId, user.id());
	}

	@PostMapping("/co-host-invitations/{invitationId}/decision")
	SharedEventResponse decideInvitation(
			@PathVariable UUID clubId,
			@PathVariable UUID invitationId,
			@RequestBody(required = false) CoHostDecisionRequest request,
			@AuthenticationPrincipal CurrentUser user) {
		return coHostService.decideInvitation(clubId, invitationId, user.id(), request);
	}

}
