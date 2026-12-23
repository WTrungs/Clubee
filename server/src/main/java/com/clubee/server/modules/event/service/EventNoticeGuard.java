package com.clubee.server.modules.event.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EventNoticeGuard implements NotificationTargetGuard {

	static final String EVENT_HIDDEN = "error.notification.eventHidden";

	static final String SHARED_HIDDEN = "error.notification.eventSharedHidden";

	private final EventRepository eventRepository;

	private final EventService eventService;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	public Set<NotificationTargetType> types() {
		return EnumSet.of(NotificationTargetType.EVENT, NotificationTargetType.EVENT_SHARED);
	}

	@Override
	public Optional<String> denialOf(UUID accountId, NotificationTarget target) {
		if (target.type() == NotificationTargetType.EVENT_SHARED) {
			UUID clubId = target.clubId();
			return clubId == null || guard.canScope(clubId, accountId, "EVT-13", "CLUB", clubId) ? Optional.empty()
				: Optional.of(SHARED_HIDDEN);
		}
		return QueryParams.uuid(target.id())
			.flatMap(id -> eventRepository.findByIdAndClubId(id, target.clubId()))
			.filter(event -> !canView(event, accountId))
			.map(event -> EVENT_HIDDEN);
	}

	private boolean canView(Event event, UUID accountId) {
		boolean reachable = guard.isRosterMember(event.getClubId(), accountId)
			|| guard.isEventStaff(event.getId(), accountId)
			|| eventService.findCoHostBoardClub(event.getId(), accountId) != null;
		return reachable && eventService.canViewEvent(event, accountId, Instant.now(clock));
	}

}
