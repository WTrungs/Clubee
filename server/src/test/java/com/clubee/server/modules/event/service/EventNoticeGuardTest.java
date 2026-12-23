package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.event.dto.CoHostClubRef;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventNoticeGuardTest {

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private final UUID clubId = UUID.randomUUID();

	private final UUID viewerId = UUID.randomUUID();

	private final Event event = event();

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventService eventService;

	@Mock
	private EventGuard guard;

	private EventNoticeGuard noticeGuard;

	@BeforeEach
	void setUp() {
		noticeGuard = new EventNoticeGuard(eventRepository, eventService, guard, Clock.fixed(NOW, ClockConfig.ZONE));
		lenient().when(eventRepository.findByIdAndClubId(event.getId(), clubId)).thenReturn(Optional.of(event));
		lenient().when(eventService.canViewEvent(eq(event), eq(viewerId), any())).thenReturn(true);
	}

	@Test
	void eventOpensForMembersStaffAndPartnerBoards() {
		assertThat(eventDenial()).contains(EventNoticeGuard.EVENT_HIDDEN);

		when(eventService.findCoHostBoardClub(event.getId(), viewerId))
			.thenReturn(new CoHostClubRef(UUID.randomUUID(), "CLB Múa"));
		assertThat(eventDenial()).isEmpty();

		when(guard.isEventStaff(event.getId(), viewerId)).thenReturn(true);
		assertThat(eventDenial()).isEmpty();

		when(guard.isRosterMember(clubId, viewerId)).thenReturn(true);
		assertThat(eventDenial()).isEmpty();
	}

	@Test
	void draftStaysHiddenFromOrdinaryMembers() {
		when(guard.isRosterMember(clubId, viewerId)).thenReturn(true);
		when(eventService.canViewEvent(event, viewerId, NOW)).thenReturn(false);

		assertThat(eventDenial()).contains(EventNoticeGuard.EVENT_HIDDEN);
	}

	@Test
	void sharedEventsOpenOnlyForThoseWhoAnswerInvitations() {
		NotificationTarget target = NotificationTarget.eventShared(clubId);
		when(guard.canScope(clubId, viewerId, "EVT-13", "CLUB", clubId)).thenReturn(false, true);

		assertThat(noticeGuard.denialOf(viewerId, target)).contains(EventNoticeGuard.SHARED_HIDDEN);
		assertThat(noticeGuard.denialOf(viewerId, target)).isEmpty();
	}

	private Optional<String> eventDenial() {
		return noticeGuard.denialOf(viewerId, NotificationTarget.event(clubId, event.getId()));
	}

	private Event event() {
		Event created = Event.create(clubId, "CLB Guitar", "Đêm nhạc", "", NOW.plusSeconds(7200),
			NOW.plusSeconds(14400), EventFormat.OFFLINE, "Hội trường B", null, null, null, true, false,
			EventStatus.APPROVED, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
