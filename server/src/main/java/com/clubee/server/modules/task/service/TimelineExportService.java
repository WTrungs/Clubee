package com.clubee.server.modules.task.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFormat;
import com.clubee.server.common.export.ExportedFile;
import com.clubee.server.common.export.ReportExporter;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.task.dto.TaskTimelineResponse;
import com.clubee.server.modules.task.dto.TimelineExportRequest;
import com.clubee.server.modules.task.dto.WorkloadScopeResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TimelineExportService {

	private final TaskWorkloadService workload;

	private final TaskGuard guard;

	private final AuditTrail auditTrail;

	private final ReportExporter exporter;

	private final Clock clock;

	@Transactional
	public ExportedFile export(UUID clubId, UUID accountId, TimelineExportRequest request) {
		List<WorkloadScopeResponse> scopes = workload.requireScopes(clubId, accountId);
		if (!ExportFormat.XLSX.extension().equals(request.format())) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.timeline.format")
				.withFieldError("format", "validation.task.timeline.format");
		}
		TaskTimelineResponse timeline = workload.timelineOf(
			clubId,
			accountId,
			scopes,
			request.scopeType(),
			request.scopeId(),
			QueryParams.date(request.from()).orElse(null),
			QueryParams.date(request.to()).orElse(null));
		TimelineFilter filter = TimelineFilter.of(request.status(), request.ownerId(), request.overdue())
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.task.timeline.status")
				.withFieldError("status", "validation.task.timeline.status"));

		ExportDocument document = TimelineDocument.of(timeline, filter, guard.resolveClubName(clubId, accountId));
		ExportedFile file = exporter.export(document, ExportFormat.XLSX, LocalDate.now(clock));
		auditTrail.recordExport(accountId, clubId, document.title() + " " + timeline.scope().name(),
			ExportFormat.XLSX, document.sheets().getFirst().rows().size());
		return file;
	}

}
