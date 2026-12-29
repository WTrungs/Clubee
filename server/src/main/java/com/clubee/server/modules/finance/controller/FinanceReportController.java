package com.clubee.server.modules.finance.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.finance.dto.FinanceReportResponse;
import com.clubee.server.modules.finance.dto.UnpaidDuesRowResponse;
import com.clubee.server.modules.finance.service.FinanceReportService;
import com.clubee.server.modules.finance.service.ReportQuery;
import com.clubee.server.modules.report.api.ReportPeriods;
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
@RequestMapping("/clubs/{clubId}/finance-report")
@RequiredArgsConstructor
public class FinanceReportController {

	private final FinanceReportService reportService;

	@GetMapping("/periods")
	ReportPeriods periods(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId) {
		return reportService.periods(clubId, user.id());
	}

	@GetMapping
	FinanceReportResponse report(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String period, @RequestParam(required = false) String key,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to,
		@RequestParam(required = false) String category, @RequestParam(required = false) String eventId) {
		return reportService.report(clubId, user.id(), new ReportQuery(period, key, from, to, category, eventId));
	}

	@GetMapping("/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String format, @RequestParam(required = false) String period,
		@RequestParam(required = false) String key, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to, @RequestParam(required = false) String category,
		@RequestParam(required = false) String eventId) {
		return ExportResponses.attachment(reportService.export(clubId, user.id(), format,
			new ReportQuery(period, key, from, to, category, eventId)));
	}

	@GetMapping("/unpaid-dues")
	PageResponse<UnpaidDuesRowResponse> unpaidDues(@AuthenticationPrincipal CurrentUser user,
		@PathVariable UUID clubId, @RequestParam(required = false) String campaignId,
		@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return reportService.unpaidDues(clubId, user.id(), campaignId, page, size);
	}

}
