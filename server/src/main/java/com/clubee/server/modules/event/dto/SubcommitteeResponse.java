package com.clubee.server.modules.event.dto;

import java.util.List;
import java.util.UUID;

public record SubcommitteeResponse(
		UUID id,
		String name,
		String description,
		Integer quota,
		SubcommitteeMemberResponse lead,
		List<SubcommitteeMemberResponse> members,
		List<String> allowedActions) {

}
