package com.clubee.server.modules.statistics.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;
import com.clubee.server.modules.statistics.service.NavCountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NavCountController {

	private final NavCountService navCountService;

	@GetMapping("/me/nav-counts")
	NavCountsResponse navCounts(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String clubId) {
		return navCountService.countsOf(user.id(), clubId);
	}

}
