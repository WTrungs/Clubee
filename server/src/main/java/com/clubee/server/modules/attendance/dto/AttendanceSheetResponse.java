package com.clubee.server.modules.attendance.dto;

import com.clubee.server.common.response.PageResponse;
import java.time.Instant;
import java.util.List;

public record AttendanceSheetResponse(
		AttendanceActivityRefResponse activity,
		String day,
		List<String> days,
		Instant opensAt,
		Instant closedAt,
		AttendancePersonRef closedBy,
		String readOnlyReason,
		Instant editableUntil,
		AttendanceCountsResponse counts,
		List<String> allowedActions,
		long version,
		PageResponse<AttendanceRowResponse> rows) {

}
