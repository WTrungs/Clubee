package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.club.api.OpenRecruitment;
import com.clubee.server.modules.club.api.PublicActivity;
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
		List<OpenRecruitmentResponse> openRecruitments,
		List<PublicNewsSummaryResponse> news,
		List<PublicEventSummaryResponse> guestEvents,
		List<PublicActivityResponse> ongoingActivities) {

	public PublicClubProfileResponse {
		openRecruitments = List.copyOf(openRecruitments);
		news = List.copyOf(news);
		guestEvents = List.copyOf(guestEvents);
		ongoingActivities = List.copyOf(ongoingActivities);
	}

	public static PublicClubProfileResponse from(Club club, List<OpenRecruitment> recruitments,
		List<PublicNewsSummaryResponse> news, List<OpenEvent> guestEvents, List<PublicActivity> ongoingActivities) {
		PublicClubCardResponse card = PublicClubCardResponse.from(club, recruitments.size());
		return new PublicClubProfileResponse(card.id(), card.name(), card.shortName(), card.field(),
			card.description(), card.logoUrl(), card.coverUrl(), card.contactEmail(), card.contactPhone(),
			card.contactUrl(), card.openRecruitmentCount(),
			recruitments.stream().map(OpenRecruitmentResponse::from).toList(), news,
			guestEvents.stream().map(event -> PublicEventSummaryResponse.from(club, event)).toList(),
			ongoingActivities.stream().map(PublicActivityResponse::from).toList());
	}

}
