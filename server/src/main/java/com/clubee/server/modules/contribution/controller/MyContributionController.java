package com.clubee.server.modules.contribution.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.contribution.dto.ContributionSummaryResponse;
import com.clubee.server.modules.contribution.service.ContributionService;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyContributionController {

	private final ContributionService contributionService;

	@GetMapping("/me/contributions")
	ContributionSummaryResponse mine(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String clubId, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to) {
		return contributionService.mine(user.id(), clubId, new ReportPeriodQuery(period, key, from, to));
	}

}
