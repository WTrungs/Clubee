package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.LeaveDecisionRequest;
import com.clubee.server.modules.roster.dto.LeaveRequestResponse;
import com.clubee.server.modules.roster.service.LeaveDecisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/leave-requests")
@RequiredArgsConstructor
public class LeaveRequestController {

	private final LeaveDecisionService service;

	@GetMapping
	PageResponse<LeaveRequestResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return service.list(clubId, user.id(), status, page, size);
	}

	@PostMapping("/{requestId}/decision")
	LeaveRequestResponse decide(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String requestId, @RequestBody LeaveDecisionRequest request) {
		return service.decide(clubId, user.id(), requestId, request);
	}

}
