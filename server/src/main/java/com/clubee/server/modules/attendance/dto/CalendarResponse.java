package com.clubee.server.modules.attendance.dto;

import java.time.LocalDate;
import java.util.List;

public record CalendarResponse(
		LocalDate from,
		LocalDate to,
		List<CalendarItemResponse> items,
		List<CalendarClubResponse> clubs) {
}
