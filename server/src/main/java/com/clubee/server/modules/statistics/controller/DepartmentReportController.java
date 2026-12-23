package com.clubee.server.modules.statistics.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.statistics.dto.DepartmentReportResponse;
import com.clubee.server.modules.statistics.dto.ReportDepartmentResponse;
import com.clubee.server.modules.statistics.service.DepartmentReportService;
import java.util.List;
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
@RequestMapping("/clubs/{clubId}")
@RequiredArgsConstructor
public class DepartmentReportController {

	private final DepartmentReportService reportService;

	@GetMapping("/report-departments")
	List<ReportDepartmentResponse> departments(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return reportService.departments(clubId, user.id());
	}

	@GetMapping("/departments/{departmentId}/report")
	DepartmentReportResponse report(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID departmentId, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to) {
		return reportService.report(clubId, departmentId, user.id(), new ReportPeriodQuery(period, key, from, to));
	}

	@GetMapping("/departments/{departmentId}/report/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID departmentId, @RequestParam(required = false) String format,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return ExportResponses.attachment(reportService.export(clubId, departmentId, user.id(), format,
			new ReportPeriodQuery(period, key, from, to)));
	}

}
