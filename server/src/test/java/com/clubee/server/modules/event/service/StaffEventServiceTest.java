package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.api.StaffEventSummary;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class StaffEventServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-20T03:00:00Z");

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	private static final UUID HOST_CLUB = UUID.randomUUID();

	private static final UUID HOME_CLUB = UUID.randomUUID();

	private final List<Event> saved = new ArrayList<>();

	@Mock
	private EventRepository events;

	@Mock
	private EventStaffRepository staff;

	@Mock
	private EventCoHostRepository coHosts;

	@Mock
	private MembershipQuery memberships;

	@Mock
	private EventGuard guard;

	private StaffEventService service;

	@BeforeEach
	void setUp() {
		service = new StaffEventService(events, staff, coHosts, memberships, guard, Clock.fixed(NOW, ClockConfig.ZONE));
		lenient().when(events.findByIdIn(anyCollection())).thenAnswer(call -> {
			Collection<UUID> ids = call.getArgument(0);
			return saved.stream().filter(event -> ids.contains(event.getId())).toList();
		});
	}

	@Test
	void collaboratorSeesOnlyActiveEventsOfOtherClubs() {
		Event running = event(HOST_CLUB, EventStatus.APPROVED);
		Event cancelled = event(HOST_CLUB, EventStatus.CANCELLED);
		Event ownClub = event(HOME_CLUB, EventStatus.APPROVED);
		when(memberships.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of(membership(MemberStatus.ACTIVE)));
		when(staff.findByAccountIdAndLeftAtIsNull(ACCOUNT_ID)).thenReturn(List.of(
			person(running, EventStaffKind.COLLABORATOR), person(cancelled, EventStaffKind.COLLABORATOR),
			person(ownClub, EventStaffKind.COLLABORATOR)));

		assertThat(service.staffEventsOf(ACCOUNT_ID)).containsExactly(
			new StaffEventSummary(running.getId(), "Đêm nhạc", HOST_CLUB, "CLB Guitar", "Cộng tác viên"));
	}

	@Test
	void formerMemberLosesEventsJoinedAsMember() {
		Event running = event(HOST_CLUB, EventStatus.APPROVED);
		when(memberships.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of());
		when(staff.findByAccountIdAndLeftAtIsNull(ACCOUNT_ID))
			.thenReturn(List.of(person(running, EventStaffKind.MEMBER)));

		assertThat(service.staffEventsOf(ACCOUNT_ID)).isEmpty();
		verifyNoInteractions(events);
	}

	@Test
	void coHostBoardSeesAcceptedEventsAndKeepsStaffTitle() {
		Event watched = event(HOST_CLUB, EventStatus.APPROVED);
		Event worked = event(HOST_CLUB, EventStatus.APPROVED);
		Event invited = event(HOST_CLUB, EventStatus.APPROVED);
		when(memberships.findCurrentByAccount(ACCOUNT_ID)).thenReturn(List.of(membership(MemberStatus.ACTIVE)));
		when(guard.canScope(HOME_CLUB, ACCOUNT_ID, "EVT-13", "CLUB", HOME_CLUB)).thenReturn(true);
		when(staff.findByAccountIdAndLeftAtIsNull(ACCOUNT_ID)).thenReturn(List.of(EventStaff.joinCoHost(worked.getId(),
			UUID.randomUUID(), ACCOUNT_ID, HOME_CLUB, false, NOW)));
		when(coHosts.findByCoHostClubIdOrderByInvitedAtDescIdDesc(HOME_CLUB))
			.thenReturn(List.of(coHost(watched, true), coHost(worked, true), coHost(invited, false)));

		assertThat(service.staffEventsOf(ACCOUNT_ID))
			.extracting(StaffEventSummary::eventId, StaffEventSummary::roleTitle)
			.containsExactlyInAnyOrder(
				tuple(watched.getId(), "Ban chủ nhiệm CLB đồng tổ chức"),
				tuple(worked.getId(), "Nhân sự CLB đồng tổ chức"));
	}

	private Event event(UUID clubId, EventStatus status) {
		Instant startAt = NOW.plus(Duration.ofDays(3));
		Event event = Event.create(clubId, "CLB Guitar", "Đêm nhạc", "Nội dung", startAt,
			startAt.plus(Duration.ofHours(2)), EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false, status,
			UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		saved.add(event);
		return event;
	}

	private static EventStaff person(Event event, EventStaffKind kind) {
		return EventStaff.join(event.getId(), UUID.randomUUID(), ACCOUNT_ID, kind, false, NOW);
	}

	private static EventCoHost coHost(Event event, boolean accepted) {
		EventCoHost coHost = EventCoHost.invite(event.getId(), HOST_CLUB, HOME_CLUB, "CLB khách", "",
			UUID.randomUUID(), NOW);
		if (accepted) {
			coHost.accept(ACCOUNT_ID, null, NOW);
		}
		return coHost;
	}

	private static MembershipView membership(MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), HOME_CLUB, ACCOUNT_ID, status, LocalDate.of(2026, 1, 1));
	}

}
