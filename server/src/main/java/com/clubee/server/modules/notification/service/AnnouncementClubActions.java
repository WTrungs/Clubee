package com.clubee.server.modules.notification.service;

import com.clubee.server.modules.club.api.ClubActionSource;
import com.clubee.server.modules.club.api.ScopedClubAction;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class AnnouncementClubActions implements ClubActionSource {

	private final AnnouncementService announcementService;

	@Override
	public Set<ScopedClubAction> actionsOf(UUID clubId, UUID accountId) {
		return announcementService.audiences(clubId, accountId).isEmpty() ? Set.of()
			: Set.of(ScopedClubAction.SEND_ANNOUNCEMENT);
	}

}
