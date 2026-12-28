package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.CreateLeaveRequest;
import com.clubee.server.modules.roster.dto.MyMembershipResponse;
import com.clubee.server.modules.roster.dto.MyMembershipTransitionRequest;
import com.clubee.server.modules.roster.dto.VersionRequest;
import com.clubee.server.modules.roster.service.MyMembershipService;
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
@RequestMapping("/clubs/{clubId}/my-membership")
@RequiredArgsConstructor
public class MyMembershipController {

	private final MyMembershipService service;

	@GetMapping
	MyMembershipResponse find(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId) {
		return service.find(clubId, user.id());
	}

	@PostMapping("/leave-requests")
	@ResponseStatus(HttpStatus.CREATED)
	MyMembershipResponse requestLeave(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestBody CreateLeaveRequest request) {
		return service.requestLeave(clubId, user.id(), request);
	}

	@PostMapping("/leave-requests/{requestId}/withdrawal")
	MyMembershipResponse withdrawLeave(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String requestId, @RequestBody VersionRequest request) {
		return service.withdrawLeave(clubId, user.id(), requestId, request);
	}

	@PostMapping("/transitions")
	MyMembershipResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@jakarta.validation.Valid @RequestBody MyMembershipTransitionRequest request) {
		return service.transition(clubId, user.id(), request);
	}

}
