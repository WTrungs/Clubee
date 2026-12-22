package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record SubcommitteeMemberResponse(
		UUID id,
		String fullName,
		String departmentName,
		String kind,
		String homeClubName,
		boolean overQuota) {

}
