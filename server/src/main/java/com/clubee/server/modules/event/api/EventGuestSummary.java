package com.clubee.server.modules.event.api;

import java.util.UUID;

public record EventGuestSummary(
		UUID registrationId,
		String fullName,
		String email,
		String phone,
		String code,
		String status,
		boolean holdsSeat) {

}
