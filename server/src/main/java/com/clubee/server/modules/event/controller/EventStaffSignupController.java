package com.clubee.server.modules.event.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.RejectStaffSignupRequest;
import com.clubee.server.modules.event.dto.StaffSignupInfoResponse;
import com.clubee.server.modules.event.dto.StaffSignupRequestDto;
import com.clubee.server.modules.event.dto.StaffSignupRequestRowResponse;
import com.clubee.server.modules.event.dto.StaffSignupSettingRequest;
import com.clubee.server.modules.event.dto.StaffSignupSettingResponse;
import com.clubee.server.modules.event.service.EventStaffSignupService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/events/{eventId}")
@RequiredArgsConstructor
public class EventStaffSignupController {

	private final EventStaffSignupService staffSignupService;

	@GetMapping("/staff-signup")
	StaffSignupInfoResponse info(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return staffSignupService.getInfo(clubId, eventId, user.id());
	}

	@PutMapping("/staff-signup")
	StaffSignupSettingResponse setOpen(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody StaffSignupSettingRequest request) {
		return staffSignupService.setOpen(clubId, eventId, user.id(), request);
	}

	@PostMapping("/staff-signups")
	@ResponseStatus(HttpStatus.CREATED)
	StaffSignupInfoResponse signUp(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody StaffSignupRequestDto request) {
		return staffSignupService.signUp(clubId, eventId, user.id(), request);
	}

	@GetMapping("/staff-signup-requests")
	List<StaffSignupRequestRowResponse> listRequests(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return staffSignupService.listRequests(clubId, eventId, user.id());
	}

	@PostMapping("/staff-signup-requests/{requestId}/approval")
	StaffSignupRequestRowResponse approve(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID requestId) {
		return staffSignupService.approve(clubId, eventId, requestId, user.id());
	}

	@PostMapping("/staff-signup-requests/{requestId}/rejection")
	StaffSignupRequestRowResponse reject(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID requestId,
			@RequestBody RejectStaffSignupRequest request) {
		return staffSignupService.reject(clubId, eventId, requestId, user.id(), request);
	}

}
