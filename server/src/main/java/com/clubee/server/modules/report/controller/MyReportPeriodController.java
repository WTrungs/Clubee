package com.clubee.server.modules.report.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.api.ReportPeriods;
import com.clubee.server.modules.report.service.ReportPeriodService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyReportPeriodController {

	private final ReportPeriodService periodService;

	@GetMapping("/me/report-periods")
	ReportPeriods periods(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String clubId) {
		return periodService.myPeriods(clubId, user.id());
	}

}
