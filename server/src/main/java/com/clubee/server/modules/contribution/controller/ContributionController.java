package com.clubee.server.modules.contribution.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.contribution.dto.AdjustContributionRequest;
import com.clubee.server.modules.contribution.dto.ContributionMemberPageResponse;
import com.clubee.server.modules.contribution.dto.ContributionRecordResponse;
import com.clubee.server.modules.contribution.dto.ContributionRulesViewResponse;
import com.clubee.server.modules.contribution.dto.ContributionSummaryResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardResponse;
import com.clubee.server.modules.contribution.dto.UpdateContributionRulesRequest;
import com.clubee.server.modules.contribution.service.ContributionExportService;
import com.clubee.server.modules.contribution.service.ContributionRulesService;
import com.clubee.server.modules.contribution.service.ContributionService;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class ContributionController {

	private final ContributionRulesService rulesService;

	private final ContributionService contributionService;

	private final ContributionExportService exportService;

	@GetMapping("/contribution-rules")
	ContributionRulesViewResponse rules(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return rulesService.view(clubId, user.id());
	}

	@PutMapping("/contribution-rules")
	ContributionRulesViewResponse updateRules(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody UpdateContributionRulesRequest request) {
		return rulesService.update(clubId, user.id(), request);
	}

	@PostMapping("/contribution-adjustments")
	@ResponseStatus(HttpStatus.CREATED)
	ContributionRecordResponse adjust(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody AdjustContributionRequest request) {
		return contributionService.adjust(clubId, user.id(), request);
	}

	@GetMapping("/contributions")
	ContributionMemberPageResponse members(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to,
		@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page) {
		return contributionService.members(clubId, user.id(), new ReportPeriodQuery(period, key, from, to), q, page);
	}

	@GetMapping("/contributions/{userId}")
	ContributionSummaryResponse member(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String userId, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to) {
		return contributionService.member(clubId, user.id(), userId, new ReportPeriodQuery(period, key, from, to));
	}

	@GetMapping("/contribution-leaderboard")
	LeaderboardResponse leaderboard(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return contributionService.leaderboard(clubId, user.id(), new ReportPeriodQuery(period, key, from, to));
	}

	@GetMapping("/contribution-report/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String format, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to) {
		return ExportResponses.attachment(exportService.export(clubId, user.id(), format,
			new ReportPeriodQuery(period, key, from, to)));
	}

}
