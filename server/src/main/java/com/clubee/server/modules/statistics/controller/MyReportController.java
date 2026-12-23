package com.clubee.server.modules.statistics.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.statistics.dto.MyAttendancePageResponse;
import com.clubee.server.modules.statistics.dto.MyReportResponse;
import com.clubee.server.modules.statistics.service.MyReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyReportController {

	private final MyReportService reportService;

	@GetMapping("/me/attendance")
	MyAttendancePageResponse attendance(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String clubId, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "20") int size) {
		return reportService.attendance(user.id(), clubId, new ReportPeriodQuery(period, key, from, to), page, size);
	}

	@GetMapping("/me/report")
	MyReportResponse report(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return reportService.report(user.id(), clubId, new ReportPeriodQuery(period, key, from, to));
	}

	@GetMapping("/me/report/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user,
		@RequestParam(required = false) String format, @RequestParam(required = false) String clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return ExportResponses.attachment(reportService.export(user.id(), clubId, format,
			new ReportPeriodQuery(period, key, from, to)));
	}

}
