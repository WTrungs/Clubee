package com.clubee.server.modules.event.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.event.dto.AddCollaboratorRequest;
import com.clubee.server.modules.event.dto.AddSubcommitteeMemberRequest;
import com.clubee.server.modules.event.dto.CreateSubcommitteeRequest;
import com.clubee.server.modules.event.dto.SetSubcommitteeLeadRequest;
import com.clubee.server.modules.event.dto.InviteCandidateResponse;
import com.clubee.server.modules.event.dto.SubcommitteeResponse;
import com.clubee.server.modules.event.service.EventSubcommitteeService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/events/{eventId}")
@RequiredArgsConstructor
public class EventSubcommitteeController {

	private final EventSubcommitteeService subcommitteeService;

	@GetMapping("/subcommittees")
	List<SubcommitteeResponse> list(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId) {
		return subcommitteeService.list(clubId, eventId, user.id());
	}

	@PostMapping("/subcommittees")
	@ResponseStatus(HttpStatus.CREATED)
	SubcommitteeResponse create(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestBody CreateSubcommitteeRequest request) {
		return subcommitteeService.create(clubId, eventId, user.id(), request);
	}

	@GetMapping("/staff-candidates")
	List<InviteCandidateResponse> staffCandidates(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@RequestParam(required = false) String q,
			@RequestParam(required = false) UUID coHostId) {
		return subcommitteeService.listStaffCandidates(clubId, eventId, user.id(), q, coHostId);
	}

	@PostMapping("/subcommittees/{subcommitteeId}/members")
	SubcommitteeResponse addMember(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID subcommitteeId,
			@RequestBody AddSubcommitteeMemberRequest request) {
		return subcommitteeService.addMember(clubId, eventId, subcommitteeId, user.id(), request);
	}

	@PostMapping("/subcommittees/{subcommitteeId}/collaborators")
	SubcommitteeResponse addCollaborator(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID subcommitteeId,
			@RequestBody AddCollaboratorRequest request) {
		return subcommitteeService.addCollaborator(clubId, eventId, subcommitteeId, user.id(), request);
	}

	@PutMapping("/subcommittees/{subcommitteeId}/lead")
	SubcommitteeResponse setLead(
			@AuthenticationPrincipal CurrentUser user,
			@PathVariable UUID clubId,
			@PathVariable UUID eventId,
			@PathVariable UUID subcommitteeId,
			@RequestBody SetSubcommitteeLeadRequest request) {
		return subcommitteeService.setLead(clubId, eventId, subcommitteeId, user.id(), request);
	}

}
