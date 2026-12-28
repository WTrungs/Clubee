package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.CreateJoinRequest;
import com.clubee.server.modules.roster.dto.JoinRequestReceipt;
import com.clubee.server.modules.roster.dto.JoinRequestResponse;
import com.clubee.server.modules.roster.service.JoinRequestService;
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
@RequestMapping("/clubs/{clubId}/join-requests")
@RequiredArgsConstructor
public class JoinRequestController {

	private final JoinRequestService service;

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	JoinRequestReceipt request(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestBody CreateJoinRequest request) {
		return service.request(clubId, user.id(), request);
	}

	@GetMapping
	PageResponse<JoinRequestResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return service.list(clubId, user.id(), page, size);
	}

}
