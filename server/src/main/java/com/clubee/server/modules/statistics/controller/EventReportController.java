package com.clubee.server.modules.statistics.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.statistics.dto.EventReportResponse;
import com.clubee.server.modules.statistics.service.EventReportService;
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
@RequestMapping("/clubs/{clubId}/events/{eventId}/report")
@RequiredArgsConstructor
public class EventReportController {

	private final EventReportService reportService;

	@GetMapping
	EventReportResponse report(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID eventId) {
		return reportService.report(clubId, eventId, user.id());
	}

	@GetMapping("/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable UUID eventId, @RequestParam(required = false) String format) {
		return ExportResponses.attachment(reportService.export(clubId, eventId, user.id(), format));
	}

}
