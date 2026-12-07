package com.clubee.server.modules.club.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.dto.ClubDirectoryEntryResponse;
import com.clubee.server.modules.club.dto.ClubTransitionRequest;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.club.dto.UpdateClubRequest;
import com.clubee.server.modules.club.service.ClubDirectoryService;
import com.clubee.server.modules.club.service.ClubService;
import jakarta.validation.Valid;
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
@RequestMapping("/clubs")
@RequiredArgsConstructor
public class ClubController {

	private final ClubService clubService;

	private final ClubDirectoryService directoryService;

	@GetMapping
	PageResponse<ClubDirectoryEntryResponse> directory(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "12") int size) {
		return directoryService.directory(user.id(), q, page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ClubDetailResponse create(@AuthenticationPrincipal CurrentUser user,
		@Valid @RequestBody CreateClubRequest request) {
		return clubService.create(user.id(), request);
	}

	@GetMapping("/{clubId}")
	ClubDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return clubService.get(clubId, user.id());
	}

	@PatchMapping("/{clubId}")
	ClubDetailResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody UpdateClubRequest request) {
		return clubService.update(clubId, user.id(), request);
	}

	@PostMapping("/{clubId}/transitions")
	ClubDetailResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody ClubTransitionRequest request) {
		return clubService.transition(clubId, user.id(), request);
	}

}
