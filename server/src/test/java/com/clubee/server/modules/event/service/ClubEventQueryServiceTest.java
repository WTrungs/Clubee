package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.api.StaffEventProvider;
import com.clubee.server.modules.account.api.StaffEventSummary;
import com.clubee.server.modules.club.api.PublicActivity;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import com.clubee.server.modules.finance.api.EventFunds;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ClubEventQueryServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-03-01T03:00:00Z");

	@Mock
	private EventActivityRepository repository;

	@Mock
	private EventFunds eventFunds;

	private ClubEventQueryService service;

	@Mock
	private StaffEventProvider staffEvents;

	@BeforeEach
	void setUp() {
		service = new ClubEventQueryService(repository, eventFunds, staffEvents, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	@Test
	void guestIsAnyoneStaffingAnEventOfTheClub() {
		UUID accountId = UUID.randomUUID();
		UUID clubId = UUID.randomUUID();
		when(staffEvents.staffEventsOf(accountId)).thenReturn(List.of(
			new StaffEventSummary(UUID.randomUUID(), "Đêm nhạc", clubId, "CLB Guitar", "Cộng tác viên")));

		assertThat(service.isGuest(clubId, accountId)).isTrue();
		assertThat(service.isGuest(UUID.randomUUID(), accountId)).isFalse();
	}

	@Test
	void ongoingFollowsTheEffectiveStatus() {
		Event started = event(EventStatus.APPROVED, Duration.ofHours(-1));
		Event marked = event(EventStatus.ONGOING, Duration.ofHours(1));
		Event upcoming = event(EventStatus.APPROVED, Duration.ofHours(1));
		Event ended = event(EventStatus.ONGOING, Duration.ofHours(-2));
		when(repository.findOngoingPublic(CLUB_ID, NOW)).thenReturn(List.of(started, marked, upcoming, ended));

		assertThat(service.ongoingActivities(CLUB_ID)).extracting(PublicActivity::id)
			.containsExactly(started.getId(), marked.getId());
	}

	@Test
	void pastKeepsThePageOfTheRepository() {
		Event event = event(EventStatus.CLOSED, Duration.ofDays(-3));
		when(repository.findPastPublic(CLUB_ID, NOW, PageRequest.of(1, 6)))
			.thenReturn(new PageImpl<>(List.of(event), PageRequest.of(1, 6), 7));

		Page<PublicActivity> past = service.pastActivities(CLUB_ID, 1, 6);

		assertThat(past.getTotalElements()).isEqualTo(7);
		assertThat(past.getContent()).containsExactly(new PublicActivity(event.getId(), "Workshop", "Nội dung",
			event.getStartAt(), event.getEndAt(), "ONLINE", ""));
	}

	@Test
	void unclosedNamesAlsoCoverEventsWithUnsettledFunds() {
		Set<UUID> unsettled = Set.of(UUID.randomUUID());
		when(eventFunds.unsettledEventIds(CLUB_ID)).thenReturn(unsettled);
		when(repository.findUnclosedNames(CLUB_ID, unsettled)).thenReturn(List.of("Workshop"));

		assertThat(service.unclosedEventNames(CLUB_ID)).containsExactly("Workshop");
	}

	private static Event event(EventStatus status, Duration startsIn) {
		UUID leadId = UUID.randomUUID();
		Instant startAt = NOW.plus(startsIn);
		Event event = Event.create(CLUB_ID, "CLB Guitar", "Workshop", "Nội dung", startAt,
			startAt.plus(Duration.ofHours(2)), EventFormat.ONLINE, "", null, null, null, false, true, status, leadId,
			leadId, leadId);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

}
