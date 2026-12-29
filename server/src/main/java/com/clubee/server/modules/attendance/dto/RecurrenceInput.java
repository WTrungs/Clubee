package com.clubee.server.modules.attendance.dto;

import java.time.LocalDate;

public record RecurrenceInput(String frequency, LocalDate until) {

	public RecurrenceInput {
		frequency = frequency == null ? "" : frequency.strip();
	}

}
