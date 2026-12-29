package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.AttendanceStatus;

final class AttendanceStatusText {

	private AttendanceStatusText() {
	}

	static String of(AttendanceStatus status) {
		return switch (status) {
			case PRESENT -> "Có mặt";
			case LATE -> "Đi muộn";
			case EXCUSED -> "Vắng có phép";
			case ABSENT -> "Vắng không phép";
		};
	}

}
