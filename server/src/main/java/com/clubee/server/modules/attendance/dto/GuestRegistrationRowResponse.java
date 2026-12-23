package com.clubee.server.modules.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record GuestRegistrationRowResponse(
		UUID id,
		String fullName,
		String emailHint,
		String phoneHint,
		String code,
		String status,
		boolean checkedIn,
		Instant checkedInAt) {

}
