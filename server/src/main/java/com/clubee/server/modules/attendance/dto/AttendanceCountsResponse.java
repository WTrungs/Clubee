package com.clubee.server.modules.attendance.dto;

public record AttendanceCountsResponse(
		int expected,
		int present,
		int late,
		int excused,
		int absent,
		int unmarked,
		int unmarkedExcused,
		int extra) {

}
