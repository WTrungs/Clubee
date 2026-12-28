package com.clubee.server.modules.roster.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.roster.dto.BacklogCandidateResponse;
import com.clubee.server.modules.roster.dto.BacklogFilter;
import com.clubee.server.modules.roster.dto.BacklogItemResponse;
import com.clubee.server.modules.roster.dto.ResolveBacklogRequest;
import com.clubee.server.modules.roster.service.BacklogQueryService;
import com.clubee.server.modules.roster.service.BacklogResolutionService;
import java.util.List;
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
@RequestMapping("/clubs/{clubId}/backlog-items")
@RequiredArgsConstructor
public class BacklogController {

	private final BacklogQueryService queries;

	private final BacklogResolutionService resolutions;

	@GetMapping
	PageResponse<BacklogItemResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@RequestParam(required = false) String status, @RequestParam(required = false) String kind,
		@RequestParam(required = false) String formerMemberId, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "50") int size) {
		return queries.list(clubId, user.id(), new BacklogFilter(status, kind, formerMemberId), page, size);
	}

	@GetMapping("/{itemId}/candidates")
	List<BacklogCandidateResponse> candidates(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String itemId, @RequestParam(required = false) String q) {
		return queries.candidates(clubId, user.id(), itemId, q);
	}

	@PostMapping("/{itemId}/resolution")
	BacklogItemResponse resolve(@AuthenticationPrincipal CurrentUser user, @PathVariable String clubId,
		@PathVariable String itemId, @RequestBody ResolveBacklogRequest request) {
		return resolutions.resolve(clubId, user.id(), itemId, request);
	}

}
