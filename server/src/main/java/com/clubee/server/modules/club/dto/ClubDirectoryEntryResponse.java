package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.Club;
import java.util.List;

public record ClubDirectoryEntryResponse(
		String id,
		String name,
		String shortName,
		String field,
		String description,
		String logoUrl,
		String coverUrl,
		String contactEmail,
		String contactPhone,
		String contactUrl,
		boolean collectsStudentId,
		MyClubMembershipResponse myMembership,
		List<String> allowedActions) {

	public ClubDirectoryEntryResponse {
		allowedActions = List.copyOf(allowedActions);
	}

	public static ClubDirectoryEntryResponse from(Club club, boolean member, MyClubMembershipResponse myMembership,
		List<String> allowedActions) {
		return new ClubDirectoryEntryResponse(club.getId().toString(), club.getName(), club.getShortName(),
			club.getField(), club.getDescription(), ClubImageUrls.logo(club, member),
			ClubImageUrls.cover(club, member), club.getContactEmail(), club.getContactPhone(),
			club.getContactUrl(), club.isCollectsStudentId(), myMembership, allowedActions);
	}

}
