package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.event.api.EventReportAccess;
import com.clubee.server.modules.event.api.EventReportSource;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventScheduleChangeRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventStatisticsRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.RegistrationStatusCount;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.finance.api.EventFunds;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventReportQueryServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID PARTNER_CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	private final UUID presidentId = UUID.randomUUID();

	private final UUID leadId = UUID.randomUUID();

	private final UUID staffId = UUID.randomUUID();

	private final UUID formerMemberId = UUID.randomUUID();

	private final UUID collaboratorId = UUID.randomUUID();

	private final UUID partnerPresidentId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final UUID outsiderId = UUID.randomUUID();

	private final EventSubcommittee logistics = subcommittee("Hậu cần");

	private final EventSubcommittee media = subcommittee("Truyền thông");

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventStatisticsRepository statisticsRepository;

	@Mock
	private EventScheduleChangeRepository scheduleChangeRepository;

	@Mock
	private EventRegistrationRepository registrationRepository;

	@Mock
	private EventCoHostRepository coHostRepository;

	@Mock
	private EventStaffRepository staffRepository;

	@Mock
	private EventSubcommitteeRepository subcommitteeRepository;

	@Mock
	private ContributionLedger ledger;

	@Mock
	private FileStorage fileStorage;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@Mock
	private ObjectProvider<ClubMembershipSummaryProvider> clubSummaryProvider;

	@Mock
	private EventNotices notices;

	@Mock
	private EventFunds eventFunds;

	private EventService eventService;

	private EventReportQueryService service;
	@Mock private com.clubee.server.common.security.ClubMutationLock locks;
	@Mock private com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;
	@Mock private com.clubee.server.modules.term.api.TermApi terms;
	@Mock private com.clubee.server.modules.event.api.EventAttendanceCounter attendanceCounter;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ClockConfig.ZONE);
		EventGuard guard = new EventGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			clubSummaryProvider, staffRepository, (club, actor, type, scope) -> {
				var access = clubAccess.accessOf(club, actor);
				var codes = new java.util.HashMap<String, java.util.Set<UUID>>();
				if (access != null) access.permissionCodes().forEach(code -> codes.put(code, java.util.Set.of(actor)));
				return new com.clubee.server.modules.org.api.ClubPermissionResult(com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, codes);
			});
		eventService = new EventService(eventRepository, scheduleChangeRepository, registrationRepository,
			coHostRepository, fileStorage, guard, new EventRolePoints(staffRepository, subcommitteeRepository, ledger),
			notices, eventFunds, mock(NewActivityGate.class),
			clock, locks, positionRecorder, terms, attendanceCounter);
		service = new EventReportQueryService(eventRepository, statisticsRepository, staffRepository,
			subcommitteeRepository, eventService, guard, clock);
		when(clubSettingsQuery.activitySettingsOf(CLUB_ID)).thenReturn(ClubActivitySettings.DEFAULTS);
		when(clubAccess.accessOf(any(), any()))
			.thenReturn(new AccessView(Set.of(), List.of(), Set.of()));
		givenMember(CLUB_ID, presidentId, PositionRole.PRESIDENT);
		givenMember(CLUB_ID, leadId);
		givenMember(CLUB_ID, staffId);
		givenMember(CLUB_ID, memberId);
		givenMember(PARTNER_CLUB_ID, partnerPresidentId, PositionRole.PRESIDENT);
		List<EventStaff> crew = List.of(
			staff(media, collaboratorId, EventStaffKind.COLLABORATOR, 4),
			staff(media, staffId, EventStaffKind.COLLABORATOR, 1), staff(logistics, staffId, EventStaffKind.MEMBER, 3),
			staff(logistics, leadId, EventStaffKind.MEMBER, 1),
			staff(logistics, formerMemberId, EventStaffKind.MEMBER, 2));
		when(staffRepository.findByEventIdAndLeftAtIsNull(EVENT_ID)).thenReturn(crew);
		when(staffRepository.findByEventIdAndAccountIdAndLeftAtIsNull(eq(EVENT_ID), any()))
			.thenAnswer(call -> crew.stream()
				.filter(staff -> staff.getAccountId().equals(call.getArgument(1)))
				.toList());
		EventCoHost partner = EventCoHost.invite(EVENT_ID, CLUB_ID, PARTNER_CLUB_ID, "CLB Kịch", "", presidentId, NOW);
		when(coHostRepository.findByEventIdAndStatus(EVENT_ID, EventCoHostStatus.ACCEPTED))
			.thenReturn(List.of(partner));
		when(subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(EVENT_ID))
			.thenReturn(List.of(logistics, media));
	}

	@Test
	void organizersReadTheReportWhileTheEventIsRunning() {
		for (EventStatus status : EventStatus.STAFF_ACTIVE) {
			givenEvent(status);
			assertThat(access(presidentId)).isEqualTo(new EventReportAccess(EVENT_ID, CLUB_ID, "Hội trại", true));
			assertThat(access(leadId).leadOrBoard()).isTrue();
			assertThat(access(staffId).leadOrBoard()).isFalse();
			assertThat(access(collaboratorId).leadOrBoard()).isFalse();
			assertThat(access(partnerPresidentId).leadOrBoard()).isFalse();
			assertError(memberId, ErrorCode.FORBIDDEN);
			assertError(formerMemberId, ErrorCode.EVENT_NOT_FOUND);
			assertError(outsiderId, ErrorCode.EVENT_NOT_FOUND);
		}
	}

	@Test
	void onlyTheHostBoardKeepsTheReportAfterwards() {
		for (EventStatus status : List.of(EventStatus.CLOSED, EventStatus.CANCELLED)) {
			givenEvent(status);
			assertThat(access(presidentId).leadOrBoard()).isTrue();
			assertError(leadId, ErrorCode.FORBIDDEN);
			assertError(staffId, ErrorCode.FORBIDDEN);
			assertError(collaboratorId, ErrorCode.EVENT_NOT_FOUND);
			assertError(partnerPresidentId, ErrorCode.EVENT_NOT_FOUND);
		}
	}

	@Test
	void boardMemberOnLeaveIsTreatedAsAnyMember() {
		givenEvent(EventStatus.APPROVED);
		when(membershipQuery.findCurrent(CLUB_ID, presidentId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, presidentId, MemberStatus.ON_LEAVE, LocalDate.of(2026, 1, 1))));
		when(clubAccess.accessOf(CLUB_ID, presidentId)).thenReturn(new AccessView(Set.of(), List.of(), Set.of()));

		assertError(presidentId, ErrorCode.FORBIDDEN);
	}

	@Test
	void unapprovedOrForeignEventLooksMissing() {
		givenEvent(EventStatus.PENDING_APPROVAL);

		assertError(memberId, ErrorCode.EVENT_NOT_FOUND);
		assertThatThrownBy(() -> service.requireAccess(PARTNER_CLUB_ID, EVENT_ID, partnerPresidentId))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
	}

	@Test
	void eventDetailOffersTheReportToItsReaders() {
		givenEvent(EventStatus.APPROVED);
		when(staffRepository.existsByEventIdAndAccountIdAndLeftAtIsNull(EVENT_ID, collaboratorId)).thenReturn(true);
		for (UUID reader : List.of(presidentId, leadId, staffId, collaboratorId, partnerPresidentId)) {
			assertThat(eventService.get(CLUB_ID, EVENT_ID, reader).allowedActions()).containsOnlyOnce("VIEW_REPORT");
		}
		assertThat(eventService.get(CLUB_ID, EVENT_ID, memberId).allowedActions()).doesNotContain("VIEW_REPORT");

		givenEvent(EventStatus.CLOSED);
		assertThat(eventService.get(CLUB_ID, EVENT_ID, presidentId).allowedActions()).contains("VIEW_REPORT");
		for (UUID former : List.of(leadId, staffId)) {
			assertThat(eventService.get(CLUB_ID, EVENT_ID, former).allowedActions()).doesNotContain("VIEW_REPORT");
		}
		for (UUID outsider : List.of(collaboratorId, partnerPresidentId)) {
			assertThatThrownBy(() -> eventService.get(CLUB_ID, EVENT_ID, outsider)).isInstanceOfSatisfying(
				BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
		}
	}

	@Test
	void sourceGroupsRegistrationsAndListsEveryoneOnce() {
		givenEvent(EventStatus.APPROVED);
		when(statisticsRepository.countRegistrations(EVENT_ID)).thenReturn(List.of(
			new RegistrationStatusCount(EventRegistrationStatus.CONFIRMED, 12, 3),
			new RegistrationStatusCount(EventRegistrationStatus.WAITLISTED, 2, 1),
			new RegistrationStatusCount(EventRegistrationStatus.CANCELLED, 4, 2)));

		EventReportSource source = service.sourceOf(access(presidentId));

		assertThat(source.registrations()).isEqualTo(new EventReportSource.Registrations(50, 12, 2, 0, 4, 4));
		assertThat(source.subcommittees()).containsExactly(
			new EventReportSource.Subcommittee(logistics.getId(), "Hậu cần"),
			new EventReportSource.Subcommittee(media.getId(), "Truyền thông"));
		assertThat(source.crew()).containsExactly(new EventReportSource.CrewMember(leadId, null, "LEAD"),
			new EventReportSource.CrewMember(staffId, "Hậu cần, Truyền thông", "MEMBER"),
			new EventReportSource.CrewMember(formerMemberId, "Hậu cần", "MEMBER"),
			new EventReportSource.CrewMember(collaboratorId, "Truyền thông", "COLLABORATOR"));
	}

	private EventReportAccess access(UUID viewerId) {
		return service.requireAccess(CLUB_ID, EVENT_ID, viewerId);
	}

	private void assertError(UUID viewerId, ErrorCode code) {
		assertThatThrownBy(() -> access(viewerId)).isInstanceOfSatisfying(BusinessException.class,
			ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

	private void givenEvent(EventStatus status) {
		Instant startAt = switch (status) {
			case ONGOING -> NOW.minus(Duration.ofHours(1));
			case ENDED -> NOW.minus(Duration.ofDays(2));
			default -> NOW.plus(Duration.ofDays(5));
		};
		Event event = Event.create(CLUB_ID, "CLB Guitar", "Hội trại", "Hai ngày một đêm", startAt,
			startAt.plus(Duration.ofDays(1)), EventFormat.OFFLINE, "Sân trường", null, 50, null, true, false, status,
			presidentId, presidentId, leadId);
		ReflectionTestUtils.setField(event, "id", EVENT_ID);
		when(eventRepository.findByIdAndClubId(EVENT_ID, CLUB_ID)).thenReturn(Optional.of(event));
	}

	private void givenMember(UUID clubId, UUID accountId, PositionRole... roles) {
		when(membershipQuery.findCurrent(clubId, accountId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), clubId, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		when(clubAccess.accessOf(clubId, accountId)).thenReturn(new AccessView(Set.of(roles), List.of(), Set.of(),
			roles.length == 0 ? Set.of() : Set.of("RPT-03", "EVT-13")));
	}

	private static EventStaff staff(EventSubcommittee subcommittee, UUID accountId, EventStaffKind kind, int minute) {
		return EventStaff.join(EVENT_ID, subcommittee.getId(), accountId, kind, false,
			NOW.plus(Duration.ofMinutes(minute)));
	}

	private static EventSubcommittee subcommittee(String name) {
		EventSubcommittee subcommittee = EventSubcommittee.create(EVENT_ID, CLUB_ID, name, "", null);
		ReflectionTestUtils.setField(subcommittee, "id", UUID.randomUUID());
		return subcommittee;
	}

}
