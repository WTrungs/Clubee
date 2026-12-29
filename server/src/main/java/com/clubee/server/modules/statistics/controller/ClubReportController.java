package com.clubee.server.modules.statistics.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.statistics.dto.ClubReportResponse;
import com.clubee.server.modules.statistics.service.ClubReportService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/clubs/{clubId}/club-report")
@RequiredArgsConstructor
public class ClubReportController {

	private final ClubReportService reportService;

	@GetMapping
	ClubReportResponse report(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return reportService.report(clubId, user.id(), new ReportPeriodQuery(period, key, from, to));
	}

	@GetMapping("/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String format, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to) {
		return ExportResponses.attachment(reportService.export(clubId, user.id(), format,
			new ReportPeriodQuery(period, key, from, to)));
	}

}
