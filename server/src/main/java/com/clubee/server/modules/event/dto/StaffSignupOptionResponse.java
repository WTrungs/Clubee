package com.clubee.server.modules.event.dto;

import java.util.List;
import java.util.UUID;

public record StaffSignupOptionResponse(
		UUID id,
		String name,
		String description,
		Integer quota,
		int memberCount,
		boolean full) {

}
