package com.clubee.server.modules.event.dto;

import java.time.Instant;

public record ScheduleChangeResponse(
		Instant fromStartAt,
		Instant fromEndAt,
		Instant toStartAt,
		Instant toEndAt,
		String reason,
		EventPersonRef actor,
		Instant at,
		Instant reconfirmDeadline) {

}
