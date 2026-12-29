package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.club.api.ClubAction;
import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.notification.api.AnnouncementAudienceSource;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AnnouncementClubActions implements ClubActionSource {

	private final List<AnnouncementAudienceSource> audiences;

	@Override
	public Set<ClubAction> actionsFor(UUID clubId, UUID accountId) {
		boolean sends = audiences.stream().anyMatch(source -> !source.groupsFor(clubId, accountId).isEmpty());
		return sends ? Set.of(ClubAction.SEND_ANNOUNCEMENT) : Set.of();
	}

}
