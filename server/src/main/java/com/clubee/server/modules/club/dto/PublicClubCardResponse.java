package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.Club;

public record PublicClubCardResponse(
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
		int openRecruitmentCount) {

	public static PublicClubCardResponse from(Club club, int openRecruitmentCount) {
		return new PublicClubCardResponse(club.getId().toString(), club.getName(), club.getShortName(),
			club.getField(), club.getDescription(), ClubImageUrls.logo(club, false),
			ClubImageUrls.cover(club, false), club.getContactEmail(), club.getContactPhone(),
			club.getContactUrl(), openRecruitmentCount);
	}

}
