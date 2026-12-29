package com.clubee.server.modules.account.api;

import java.util.List;
import java.util.UUID;

public record ClubMembershipSummary(
		UUID clubId,
		String clubName,
		String shortName,
		String logoUrl,
		String coverUrl,
		String field,
		String memberStatus,
		String departmentName,
		List<String> positionTitles,
		long memberCount,
		String clubStatus) {

	public ClubMembershipSummary {
		positionTitles = List.copyOf(positionTitles);
	}

}
