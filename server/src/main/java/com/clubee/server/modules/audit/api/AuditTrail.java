package com.clubee.server.modules.audit.api;

import com.clubee.server.common.export.ExportFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public interface AuditTrail {

	String EXPORT_REPORT = "EXPORT_REPORT";

	void record(AuditRecord record);

	default void recordExport(UUID actorId, UUID clubId, String report, ExportFormat format, long rows) {
		Objects.requireNonNull(clubId, "clubId");
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("report", report);
		after.put("format", format.name());
		after.put("rows", rows);
		record(new AuditRecord(clubId, actorId, EXPORT_REPORT, AuditObjectType.CLUB, clubId.toString(), report, null,
			after, null));
	}

}
