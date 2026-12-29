package com.clubee.server.modules.statistics.dto;

import com.clubee.server.modules.attendance.api.ActivityType;
import com.clubee.server.modules.attendance.api.AttendanceTally;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MyAttendancePageResponse(List<Row> content, int page, int size, long totalElements, int totalPages,
	ReportRange range, AttendanceTally tally) {

	public record Row(UUID id, Activity activity, LocalDate date, String status, String method, boolean edited) {
	}

	public record Activity(ActivityType type, UUID id, String title) {
	}

}
