package com.clubee.server.modules.attendance.dto;

import java.time.Instant;

public record UpdateSessionRequest(
		String title,
		String description,
		Instant startAt,
		Instant endAt,
		String location,
		Integer capacity,
		Instant registrationDeadline,
		Long version) {

	public UpdateSessionRequest {
		title = title == null ? "" : title.strip();
		description = description == null ? "" : description.strip();
		location = location == null ? "" : location.strip();
	}

}
