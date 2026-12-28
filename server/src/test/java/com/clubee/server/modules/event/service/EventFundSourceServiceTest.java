package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.FundEvent;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventFundSourceServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID PARTNER_CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private final UUID accountId = UUID.randomUUID();

	private final Event led = event("Đêm nhạc", EventStatus.APPROVED, accountId, Duration.ofDays(3));

	private final Event other = event("Workshop", EventStatus.REGISTRATION_OPEN, UUID.randomUUID(),
		Duration.ofDays(5));

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventStaffRepository staffRepository;

	@Mock
	private EventCoHostRepository coHostRepository;

	@Mock
	private EventGuard guard;

	private EventFundSourceService service;

	@BeforeEach
	void setUp() {
		service = new EventFundSourceService(eventRepository, staffRepository, coHostRepository, guard,
			Clock.fixed(NOW, ClockConfig.ZONE));
		when(eventRepository.findByClubIdAndStatusIn(CLUB_ID, EventStatus.STAFF_ACTIVE))
			.thenReturn(List.of(led, other));
	}

	@Test
	void fundEventsCarryTheEffectiveStatus() {
		Event ended = event("Trại hè", EventStatus.ONGOING, accountId, Duration.ofDays(-2));
		Event cancelled = event("Dã ngoại", EventStatus.CANCELLED, accountId, Duration.ofDays(-2));
		List<UUID> ids = List.of(led.getId(), ended.getId(), cancelled.getId());
		when(eventRepository.findByIdIn(ids)).thenReturn(List.of(led, ended, cancelled));

		assertThat(service.find(ids)).containsExactly(
			new FundEvent(led.getId(), "Đêm nhạc", "APPROVED", led.getStartAt(), false, false),
			new FundEvent(ended.getId(), "Trại hè", "ENDED", ended.getStartAt(), true, false),
			new FundEvent(cancelled.getId(), "Dã ngoại", "CANCELLED", cancelled.getStartAt(), false, true));
	}

	@Test
	void leadMustStillBeAnActiveMember() {
		when(guard.isActiveMember(CLUB_ID, accountId)).thenReturn(true).thenReturn(false);

		assertThat(service.accessOf(CLUB_ID, accountId))
			.isEqualTo(new EventFundAccess(Set.of(led.getId()), Set.of(led.getId())));
		assertThat(service.accessOf(CLUB_ID, accountId)).isEqualTo(EventFundAccess.NONE);
	}

	@Test
	void crewSeesTheFundButLosesItWithTheMembershipUnlessTheyCameFromOutside() {
		UUID staffId = UUID.randomUUID();
		when(staffRepository.findByAccountIdAndLeftAtIsNull(staffId)).thenReturn(List.of(
			staff(led.getId(), staffId, EventStaffKind.MEMBER),
			staff(other.getId(), staffId, EventStaffKind.COLLABORATOR),
			staff(UUID.randomUUID(), staffId, EventStaffKind.COLLABORATOR)));
		when(guard.isRosterMember(CLUB_ID, staffId)).thenReturn(true).thenReturn(false);

		assertThat(service.accessOf(CLUB_ID, staffId))
			.isEqualTo(new EventFundAccess(Set.of(), Set.of(led.getId(), other.getId())));
		assertThat(service.accessOf(CLUB_ID, staffId))
			.isEqualTo(new EventFundAccess(Set.of(), Set.of(other.getId())));
	}

	@Test
	void coHostBoardSeesOnlyTheEventsTheyShare() {
		UUID partnerPresidentId = UUID.randomUUID();
		when(coHostRepository.findByHostClubIdAndStatus(CLUB_ID, EventCoHostStatus.ACCEPTED)).thenReturn(List.of(
			coHost(other.getId(), PARTNER_CLUB_ID, 1), coHost(led.getId(), UUID.randomUUID(), 2),
			coHost(UUID.randomUUID(), PARTNER_CLUB_ID, 3)));
		when(guard.representsCoHost(PARTNER_CLUB_ID, partnerPresidentId)).thenReturn(true);

		assertThat(service.accessOf(CLUB_ID, partnerPresidentId))
			.isEqualTo(new EventFundAccess(Set.of(), Set.of(other.getId())));
		assertThat(service.accessOf(CLUB_ID, UUID.randomUUID())).isEqualTo(EventFundAccess.NONE);
	}

	@Test
	void coHostsAreListedInInvitationOrder() {
		UUID earlier = UUID.randomUUID();
		when(coHostRepository.findByEventIdAndStatus(led.getId(), EventCoHostStatus.ACCEPTED))
			.thenReturn(List.of(coHost(led.getId(), PARTNER_CLUB_ID, 5), coHost(led.getId(), earlier, 1)));

		assertThat(service.coHostClubIdsOf(led.getId())).containsExactly(earlier, PARTNER_CLUB_ID);
	}

	private static Event event(String name, EventStatus status, UUID leadId, Duration startsIn) {
		Event event = Event.create(CLUB_ID, "CLB Guitar", name, "", NOW.plus(startsIn),
			NOW.plus(startsIn).plus(Duration.ofHours(2)), EventFormat.OFFLINE, "Hội trường", null, null, null, false,
			false, status, leadId, leadId, leadId);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

	private static EventStaff staff(UUID eventId, UUID accountId, EventStaffKind kind) {
		return EventStaff.join(eventId, UUID.randomUUID(), accountId, kind, false, NOW);
	}

	private static EventCoHost coHost(UUID eventId, UUID clubId, int invitedDay) {
		EventCoHost coHost = EventCoHost.invite(eventId, CLUB_ID, clubId, "CLB Nhảy", "", UUID.randomUUID(),
			NOW.plus(Duration.ofDays(invitedDay)));
		ReflectionTestUtils.setField(coHost, "id", UUID.randomUUID());
		coHost.accept(UUID.randomUUID(), null, NOW);
		return coHost;
	}

}
