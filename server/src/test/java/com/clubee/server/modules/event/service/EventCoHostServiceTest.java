package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubDirectoryQuery;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.api.ClubSummaryRef;
import com.clubee.server.modules.event.dto.CoHostDecisionRequest;
import com.clubee.server.modules.event.dto.CoHostResponse;
import com.clubee.server.modules.event.dto.InviteCoHostRequest;
import com.clubee.server.modules.event.dto.RemoveCoHostRequest;
import com.clubee.server.modules.event.dto.SharedEventResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventCoHostServiceTest {

	private static final UUID HOST_CLUB_ID = UUID.randomUUID();

	private static final UUID COHOST_CLUB_ID = UUID.randomUUID();

	private static final UUID HOST_LEAD_ID = UUID.randomUUID();

	private static final UUID COHOST_BOARD_ID = UUID.randomUUID();

	private static final UUID COHOST_STAFF_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventCoHostRepository coHostRepository;

	@Mock
	private EventStaffRepository staffRepository;

	@Mock
	private EventSubcommitteeRepository subcommitteeRepository;

	@Mock
	private ClubDirectoryQuery clubDirectoryQuery;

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

	private EventCoHostService service;
	@Mock private com.clubee.server.common.security.ClubMutationLock locks;
	@Mock private com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;
	@Mock private com.clubee.server.modules.audit.api.AuditTrail audit;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		EventGuard guard = new EventGuard(
			membershipQuery, clubAccess, accountDirectory, clubSettingsQuery, clubSummaryProvider, staffRepository,
			(club, actor, type, scope) -> {
				var access = clubAccess.accessOf(club, actor);
				var codes = new java.util.HashMap<String, java.util.Set<UUID>>();
				if (access != null) access.permissionCodes().forEach(code -> codes.put(code, java.util.Set.of(actor)));
				return new com.clubee.server.modules.org.api.ClubPermissionResult(com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, codes);
			});
		service = new EventCoHostService(
			eventRepository, coHostRepository, staffRepository, subcommitteeRepository, clubDirectoryQuery, guard,
			notices, clock, locks, positionRecorder, audit);

		lenient().when(membershipQuery.findCurrent(HOST_CLUB_ID, HOST_LEAD_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), HOST_CLUB_ID, HOST_LEAD_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		lenient().when(membershipQuery.findCurrent(COHOST_CLUB_ID, COHOST_BOARD_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), COHOST_CLUB_ID, COHOST_BOARD_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		lenient().when(clubAccess.accessOf(HOST_CLUB_ID, HOST_LEAD_ID)).thenReturn(new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_EVENT_STAFF), Set.of("EVT-08", "EVT-12")));
		lenient().when(clubAccess.accessOf(COHOST_CLUB_ID, COHOST_BOARD_ID)).thenReturn(new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.APPROVE_EVENT), Set.of("EVT-05", "EVT-13")));
		lenient().when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			HOST_LEAD_ID, new PersonName(HOST_LEAD_ID, "Trưởng BTC"),
			COHOST_BOARD_ID, new PersonName(COHOST_BOARD_ID, "Chủ nhiệm CLB B")));
	}

	@Test
	void inviteAcceptAndRemoveRevokesCoHostStaffAndSubcommitteeLead() {
		Event event = Event.create(
			HOST_CLUB_ID, "CLB Guitar", "Đêm nhạc liên CLB", "Phối hợp tổ chức",
			NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(5)).plus(Duration.ofHours(3)),
			EventFormat.OFFLINE, "Hội trường A", null, 200, null, true, false,
			EventStatus.APPROVED, HOST_LEAD_ID, HOST_LEAD_ID, HOST_LEAD_ID);
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);

		when(eventRepository.findByIdAndClubIdForUpdate(eventId, HOST_CLUB_ID)).thenReturn(Optional.of(event));
		when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
		when(clubDirectoryQuery.findActiveClub(COHOST_CLUB_ID))
			.thenReturn(Optional.of(new ClubSummaryRef(COHOST_CLUB_ID, "CLB Truyền thông")));
		when(coHostRepository.existsByEventIdAndCoHostClubIdAndStatusIn(any(), any(), any())).thenReturn(false);

		UUID coHostId = UUID.randomUUID();
		EventCoHost[] holder = new EventCoHost[1];
		when(coHostRepository.saveAndFlush(any(EventCoHost.class))).thenAnswer(inv -> {
			EventCoHost ch = inv.getArgument(0);
			if (ch.getId() == null) {
				ReflectionTestUtils.setField(ch, "id", coHostId);
			}
			holder[0] = ch;
			return ch;
		});
		when(staffRepository.findByEventIdAndLeftAtIsNull(eventId)).thenReturn(List.of());

		CoHostResponse invited = service.invite(
			HOST_CLUB_ID, eventId, HOST_LEAD_ID, new InviteCoHostRequest(COHOST_CLUB_ID, "Mời phối hợp truyền thông"));
		assertThat(invited.status()).isEqualTo("SENT");
		assertThat(invited.club().name()).isEqualTo("CLB Truyền thông");
		verify(notices).coHostInvited(event, holder[0], HOST_LEAD_ID);

		when(coHostRepository.findByIdAndCoHostClubId(coHostId, COHOST_CLUB_ID)).thenAnswer(inv -> Optional.of(holder[0]));
		SharedEventResponse accepted = service.decideInvitation(
			COHOST_CLUB_ID, coHostId, COHOST_BOARD_ID, new CoHostDecisionRequest("ACCEPT", "Đồng ý phối hợp", 0L));
		assertThat(accepted.status()).isEqualTo("ACCEPTED");
		verify(notices).coHostDecided(event, holder[0], COHOST_BOARD_ID);

		assertThatThrownBy(() -> service.decideInvitation(
			COHOST_CLUB_ID, coHostId, COHOST_BOARD_ID, new CoHostDecisionRequest("DECLINE", "Đổi ý không tham gia", 0L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.CO_HOST_NOT_PENDING);

		UUID subId = UUID.randomUUID();
		EventSubcommittee sub = EventSubcommittee.create(eventId, HOST_CLUB_ID, "Truyền thông", "", 5);
		ReflectionTestUtils.setField(sub, "id", subId);
		sub.assignLead(COHOST_STAFF_ID);
		EventStaff coHostStaff = EventStaff.joinCoHost(eventId, subId, COHOST_STAFF_ID, COHOST_CLUB_ID, false, NOW);

		when(coHostRepository.findByIdAndEventIdAndHostClubId(coHostId, eventId, HOST_CLUB_ID))
			.thenAnswer(inv -> Optional.of(holder[0]));
		when(staffRepository.findByEventIdAndSourceClubIdAndLeftAtIsNull(eventId, COHOST_CLUB_ID))
			.thenReturn(List.of(coHostStaff));
		when(subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)).thenReturn(List.of(sub));

		CoHostResponse removed = service.remove(
			HOST_CLUB_ID, eventId, coHostId, HOST_LEAD_ID, new RemoveCoHostRequest("CLB kia rút khỏi kế hoạch", 0L));
		assertThat(removed.status()).isEqualTo("REMOVED");
		assertThat(coHostStaff.isActive()).isFalse();
		assertThat(sub.getLeadAccountId()).isNull();
		verify(notices).coHostRemoved(eq(event), same(holder[0]),
			argThat(staffIds -> List.copyOf(staffIds).equals(List.of(COHOST_STAFF_ID))), eq(HOST_LEAD_ID));
	}

}
