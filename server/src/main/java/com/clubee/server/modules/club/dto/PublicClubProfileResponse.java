package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.Club;
import java.util.List;

public record PublicClubProfileResponse(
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
		int openRecruitmentCount,
		List<Object> openRecruitments,
		List<PublicNewsSummaryResponse> news,
		List<Object> guestEvents) {

	public PublicClubProfileResponse {
		openRecruitments = List.copyOf(openRecruitments);
		news = List.copyOf(news);
		guestEvents = List.copyOf(guestEvents);
	}

	public static PublicClubProfileResponse from(Club club, List<PublicNewsSummaryResponse> news) {
		PublicClubCardResponse card = PublicClubCardResponse.from(club);
		return new PublicClubProfileResponse(card.id(), card.name(), card.shortName(), card.field(),
			card.description(), card.logoUrl(), card.coverUrl(), card.contactEmail(), card.contactPhone(),
			card.contactUrl(), card.openRecruitmentCount(), List.of(), news, List.of());
	}

}
