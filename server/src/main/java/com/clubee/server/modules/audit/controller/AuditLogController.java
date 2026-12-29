package com.clubee.server.modules.audit.controller;

import com.clubee.server.common.export.ExportResponses;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.audit.dto.AuditLogEntryResponse;
import com.clubee.server.modules.audit.dto.PersonRefResponse;
import com.clubee.server.modules.audit.service.AuditLogFilter;
import com.clubee.server.modules.audit.service.AuditLogService;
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
public class AuditLogController {

	private final AuditLogService auditLogService;

	@GetMapping("/audit-logs")
	PageResponse<AuditLogEntryResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String actorId, @RequestParam(required = false) String objectType,
		@RequestParam(required = false) String objectId, @RequestParam(required = false) String from,
		@RequestParam(required = false) String to, @RequestParam(defaultValue = "0") int page,
		@RequestParam(defaultValue = "50") int size) {
		return auditLogService.list(clubId, user.id(), new AuditLogFilter(actorId, objectType, objectId, from, to),
			page, size);
	}

	@GetMapping("/audit-logs/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String format, @RequestParam(required = false) String actorId,
		@RequestParam(required = false) String objectType, @RequestParam(required = false) String objectId,
		@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		return ExportResponses.attachment(auditLogService.export(clubId, user.id(), format,
			new AuditLogFilter(actorId, objectType, objectId, from, to)));
	}

	@GetMapping("/audit-log-actors")
	List<PersonRefResponse> actors(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String q) {
		return auditLogService.actors(clubId, user.id(), q);
	}

}
