package com.clubee.server.modules.attendance.dto;

public record AttendanceRowResponse(
		AttendancePersonRef person,
		String departmentName,
		boolean extra,
		AttendanceRecordDetailResponse record,
		AttendanceAbsenceNoteResponse absenceRequest) {

}
