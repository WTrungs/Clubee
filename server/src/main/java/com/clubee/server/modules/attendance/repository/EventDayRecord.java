package com.clubee.server.modules.attendance.repository;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import java.time.LocalDate;
import java.util.UUID;

public record EventDayRecord(UUID accountId, LocalDate day, AttendanceStatus status, boolean extra) {

	public boolean attended() {
		return status == AttendanceStatus.PRESENT || status == AttendanceStatus.LATE;
	}

}
