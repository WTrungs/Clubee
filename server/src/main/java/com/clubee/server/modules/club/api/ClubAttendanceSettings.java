package com.clubee.server.modules.club.api;

public record ClubAttendanceSettings(
		int registrationCancelHours,
		int attendanceLeadMinutes,
		int attendanceQrRotateSeconds,
		int attendanceEditHours) {

	public static final ClubAttendanceSettings DEFAULTS = new ClubAttendanceSettings(24, 15, 30, 48);

}
