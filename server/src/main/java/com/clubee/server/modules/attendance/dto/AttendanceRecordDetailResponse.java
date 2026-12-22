package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.List;

public record AttendanceRecordDetailResponse(
		String status,
		String method,
		Instant recordedAt,
		AttendancePersonRef recordedBy,
		List<AttendanceChangeResponse> changes,
		long version) {

}
