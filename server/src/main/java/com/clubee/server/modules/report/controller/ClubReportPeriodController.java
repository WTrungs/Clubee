package com.clubee.server.modules.report.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.service.ClubReportPeriodService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ClubReportPeriodController {

	private final ClubReportPeriodService periodService;

	@GetMapping("/clubs/{clubId}/report-periods")
	ReportPeriods periods(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return periodService.periods(clubId, user.id());
	}

}
