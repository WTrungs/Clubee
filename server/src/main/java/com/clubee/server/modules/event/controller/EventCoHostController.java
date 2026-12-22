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
	private final EventCoHostService service;

	@GetMapping("/events/{eventId}/co-hosts")
	List<CoHostResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return service.list(clubId, eventId, user.id());
	}

	@PostMapping("/events/{eventId}/co-hosts")
	@ResponseStatus(HttpStatus.CREATED)
	CoHostResponse invite(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID eventId, @RequestBody InviteCoHostRequest request) {
		return service.invite(clubId, eventId, user.id(), request);
	}

	@PostMapping("/events/{eventId}/co-hosts/{coHostId}/removal")
	CoHostResponse remove(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID eventId, @PathVariable UUID coHostId, @RequestBody RemoveCoHostRequest request) {
		return service.remove(clubId, eventId, coHostId, user.id(), request);
	}

	@GetMapping("/co-host-invitations")
	List<SharedEventResponse> incoming(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return service.incoming(clubId, user.id());
	}

	@PostMapping("/co-host-invitations/{invitationId}/decision")
	SharedEventResponse decide(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
			@PathVariable UUID invitationId, @RequestBody CoHostDecisionRequest request) {
		return service.decide(clubId, invitationId, user.id(), request);
	}
}
