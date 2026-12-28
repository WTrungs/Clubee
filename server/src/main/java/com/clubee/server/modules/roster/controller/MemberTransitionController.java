package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.MemberDetailResponse;
import com.clubee.server.modules.roster.dto.MemberTransitionRequest;
import com.clubee.server.modules.roster.service.MemberTransitionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/members/{membershipId}/transitions")
@RequiredArgsConstructor
public class MemberTransitionController {

	private final MemberTransitionService service;

	@PostMapping
	MemberDetailResponse transition(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String membershipId, @RequestBody MemberTransitionRequest request) {
		return service.transition(clubId, user.id(), membershipId, request);
	}

}
