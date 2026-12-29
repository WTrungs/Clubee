package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.api.EventStaffRole;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.api.EventAttendanceCounter;
import com.clubee.server.modules.event.dto.EventDetailResponse;
import com.clubee.server.modules.event.dto.EventSummaryResponse;
import com.clubee.server.modules.event.dto.EventTransitionRequest;
import com.clubee.server.modules.event.dto.RescheduleEventRequest;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventScheduleChange;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventScheduleChangeRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.finance.api.EventFundState;
import com.clubee.server.modules.finance.api.EventFunds;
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
class EventServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID BOARD_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private EventRepository eventRepository;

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

	@Mock
	private NewActivityGate activityGate;

	private EventService eventService;
	@Mock private com.clubee.server.common.security.ClubMutationLock locks;
	@Mock private com.clubee.server.modules.org.api.EventPositionRecorder positionRecorder;
	@Mock private com.clubee.server.modules.term.api.TermApi terms;
	@Mock private EventAttendanceCounter attendanceCounter;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.activitySettingsOf(CLUB_ID)).thenReturn(ClubActivitySettings.DEFAULTS);
		lenient().when(staffRepository.existsByEventIdAndAccountIdAndLeftAtIsNull(any(), any())).thenReturn(false);
		EventGuard guard = new EventGuard(
			membershipQuery, clubAccess, accountDirectory, clubSettingsQuery, clubSummaryProvider, staffRepository,
			(club, actor, type, scope) -> {
				var access = clubAccess.accessOf(club, actor);
				var codes = new java.util.HashMap<String, Set<UUID>>();
				if (access != null) access.permissionCodes().forEach(code -> codes.put(code, Set.of(actor)));
				return new com.clubee.server.modules.org.api.ClubPermissionResult(
					com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED, codes);
			});
		eventService = new EventService(
			eventRepository, scheduleChangeRepository, registrationRepository, coHostRepository, fileStorage, guard,
			new EventRolePoints(staffRepository, subcommitteeRepository, ledger), notices, eventFunds,
			activityGate, clock, locks, positionRecorder, terms, attendanceCounter);
	}

	@Test
	void eventIntervalsOverlapTermUsingExclusiveEnd() {
		Instant from = Instant.parse("2025-12-31T17:00:00Z");
		Instant until = Instant.parse("2026-12-31T17:00:00Z");
		assertThat(EventService.overlaps(from.minusSeconds(60), from.plusSeconds(60), from, until)).isTrue();
		assertThat(EventService.overlaps(until.minusSeconds(60), until.plusSeconds(60), from, until)).isTrue();
		assertThat(EventService.overlaps(from.minusSeconds(60), from, from, until)).isFalse();
		assertThat(EventService.overlaps(until, until.plusSeconds(60), from, until)).isFalse();
	}

	@Test
	void createByBoardAutoApprovesAndAllowsOpenRegistration() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"),
			Set.of(PermissionKey.CREATE_EVENT, PermissionKey.APPROVE_EVENT, PermissionKey.RUN_EVENT),
			Set.of("EVT-01", "EVT-03", "EVT-04", "EVT-05")));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> {
			Event e = inv.getArgument(0);
			if (e.getId() == null) {
				ReflectionTestUtils.setField(e, "id", UUID.randomUUID());
			}
			return e;
		});
		when(registrationRepository.findActiveByEventId(any())).thenReturn(List.of());
		when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(any())).thenReturn(Optional.empty());

		EventDetailResponse created = eventService.create(CLUB_ID, BOARD_ID, new CreateEventRequest(
			"Đêm nhạc Acoustic", "Chương trình giao lưu âm nhạc",
			NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(5)).plus(Duration.ofHours(3)),
			"OFFLINE", "Hội trường A", null, 100, null, true, false, BOARD_ID));

		assertThat(created.status()).isEqualTo("APPROVED");
		assertThat(created.allowedActions()).contains("OPEN_REGISTRATION", "RESCHEDULE", "CANCEL");
		verify(eventFunds).ensure(CLUB_ID, created.id());
		verify(notices).leadChosen(any(Event.class), eq(BOARD_ID));
	}

	@Test
	void rescheduleMovesConfirmedMembersToPendingReconfirm() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"),
			Set.of(PermissionKey.CREATE_EVENT, PermissionKey.APPROVE_EVENT, PermissionKey.RUN_EVENT)));
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Workshop", "Nội dung",
			NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(5)).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false,
			EventStatus.REGISTRATION_OPEN, BOARD_ID, BOARD_ID, BOARD_ID);
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);

		EventRegistration reg = EventRegistration.forMember(
			eventId, CLUB_ID, MEMBER_ID, EventRegistrationStatus.CONFIRMED, NOW.minusSeconds(100));
		EventRegistration mine = EventRegistration.forMember(
			eventId, CLUB_ID, BOARD_ID, EventRegistrationStatus.CONFIRMED, NOW.minusSeconds(200));
		when(eventRepository.findByIdAndClubIdForUpdate(eventId, CLUB_ID)).thenReturn(Optional.of(event));
		when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));
		when(registrationRepository.findActiveByEventId(eventId)).thenReturn(List.of(mine, reg));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(eventId)).thenReturn(Optional.empty());

		eventService.reschedule(CLUB_ID, eventId, BOARD_ID, new RescheduleEventRequest(
			NOW.plus(Duration.ofDays(7)), NOW.plus(Duration.ofDays(7)).plus(Duration.ofHours(2)),
			null, "Thay đổi lịch hội trường của trường", 0L));

		assertThat(reg.getStatus()).isEqualTo(EventRegistrationStatus.RECONFIRM_PENDING);
		assertThat(reg.getReconfirmDeadline()).isEqualTo(NOW.plus(Duration.ofHours(48)));
		assertThat(mine.getStatus()).isEqualTo(EventRegistrationStatus.CONFIRMED);
		assertThat(mine.getReconfirmDeadline()).isNull();
		verify(scheduleChangeRepository).save(any());
		verify(notices).rescheduled(eq(event), any(EventScheduleChange.class), eq(List.of(mine, reg)));
	}

	@Test
	void cancelRequiresReasonAndChecksVersion() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.CREATE_EVENT), Set.of("EVT-03")));
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Workshop", "Nội dung",
			NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(5)).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false,
			EventStatus.APPROVED, BOARD_ID, BOARD_ID, BOARD_ID);
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);
		when(eventRepository.findByIdAndClubIdForUpdate(eventId, CLUB_ID)).thenReturn(Optional.of(event));

		assertThatThrownBy(() -> eventService.transition(
			CLUB_ID, eventId, BOARD_ID, new EventTransitionRequest("CANCEL", 99L, null, "Lý do hợp lệ dài hơn 5")))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);
		verifyNoInteractions(notices);

		EventRegistration reg = EventRegistration.forMember(
			eventId, CLUB_ID, MEMBER_ID, EventRegistrationStatus.CONFIRMED, NOW.minusSeconds(100));
		when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));
		when(registrationRepository.findActiveByEventId(eventId)).thenReturn(List.of(reg));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(eventId)).thenReturn(Optional.empty());
		eventService.transition(
			CLUB_ID, eventId, BOARD_ID, new EventTransitionRequest("CANCEL", 0L, null, "Hội trường sửa chữa"));
		verify(notices).cancelled(event, List.of(reg), "Hội trường sửa chữa", BOARD_ID);
	}

	@Test
	void approvingCreatesTheFundButDraftsHaveNone() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.APPROVE_EVENT)));
		mockMember(MEMBER_ID, AccessView.NONE);
		Event event = givenEvent(EventStatus.PENDING_APPROVAL, Duration.ofDays(5));

		EventDetailResponse draft = eventService.create(CLUB_ID, MEMBER_ID, new CreateEventRequest(
			"Đêm nhạc Acoustic", "", NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(6)), "OFFLINE",
			"Hội trường A", null, 100, null, true, false, null));
		assertThat(draft.status()).isEqualTo("DRAFT");
		assertThat(draft.fundId()).isNull();
		assertThat(draft.fundStatus()).isNull();
		assertThat(draft.openAdvanceCount()).isNull();
		verify(eventFunds, never()).ensure(any(), any());

		eventService.transition(CLUB_ID, event.getId(), BOARD_ID,
			new EventTransitionRequest("APPROVE", 0L, null, null));
		verify(eventFunds).ensure(CLUB_ID, event.getId());
	}

	@Test
	void closingWaitsForOpenAdvancesThenForTheSettlement() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.RUN_EVENT), Set.of("EVT-09")));
		mockMember(MEMBER_ID, AccessView.NONE);
		Event event = givenEvent(EventStatus.APPROVED, Duration.ofDays(-1));
		EventTransitionRequest close = new EventTransitionRequest("CLOSE", 0L, null, null);
		UUID fundId = UUID.randomUUID();
		when(eventFunds.find(event.getId())).thenReturn(Optional.of(new EventFundState(fundId, "OPEN", false, 2)));
		Event running = givenEvent(EventStatus.APPROVED, Duration.ofDays(1));

		assertThatThrownBy(() -> eventService.transition(CLUB_ID, running.getId(), MEMBER_ID, close))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_TRANSITION));
		assertThatThrownBy(() -> eventService.transition(CLUB_ID, event.getId(), MEMBER_ID, close))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		assertThatThrownBy(() -> eventService.transition(CLUB_ID, event.getId(), BOARD_ID, close))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.EVENT_HAS_OPEN_ADVANCES);
				assertThat(error.getArgs()).containsExactly("2");
			});
		for (Optional<EventFundState> unsettled : List.of(Optional.<EventFundState>empty(),
			Optional.of(new EventFundState(fundId, "OPEN", false, 0)))) {
			when(eventFunds.find(event.getId())).thenReturn(unsettled);
			assertThatThrownBy(() -> eventService.transition(CLUB_ID, event.getId(), BOARD_ID, close))
				.isInstanceOfSatisfying(BusinessException.class,
					error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FUND_NOT_SETTLED));
		}
		assertThat(event.getStatus()).isEqualTo(EventStatus.APPROVED);
		verifyNoInteractions(ledger);
	}

	@Test
	void fundIsShownToTheBoardAndCloseWaitsForTheSettlement() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.RUN_EVENT), Set.of("EVT-09")));
		mockMember(MEMBER_ID, AccessView.NONE);
		Event event = givenEvent(EventStatus.APPROVED, Duration.ofDays(-1));
		when(eventRepository.findByIdAndClubId(event.getId(), CLUB_ID)).thenReturn(Optional.of(event));
		UUID fundId = UUID.randomUUID();
		when(eventFunds.find(event.getId())).thenReturn(Optional.of(new EventFundState(fundId, "OPEN", false, 1)));

		EventDetailResponse board = eventService.get(CLUB_ID, event.getId(), BOARD_ID);
		assertThat(board.fundId()).isEqualTo(fundId);
		assertThat(board.fundStatus()).isEqualTo("OPEN");
		assertThat(board.openAdvanceCount()).isEqualTo(1);
		assertThat(board.allowedActions()).contains("VIEW_FUND").doesNotContain("CLOSE");

		EventDetailResponse member = eventService.get(CLUB_ID, event.getId(), MEMBER_ID);
		assertThat(member.fundId()).isEqualTo(fundId);
		assertThat(member.fundStatus()).isNull();
		assertThat(member.openAdvanceCount()).isNull();
		assertThat(member.allowedActions()).doesNotContain("VIEW_FUND");

		when(eventFunds.find(event.getId())).thenReturn(Optional.of(new EventFundState(fundId, "SETTLED", true, 0)));
		assertThat(eventService.get(CLUB_ID, event.getId(), BOARD_ID).allowedActions()).contains("VIEW_FUND", "CLOSE");
	}

	@Test
	void coHostBoardSeesTheFundOnlyWhileTheEventIsActive() {
		UUID partnerClubId = UUID.randomUUID();
		UUID partnerId = UUID.randomUUID();
		lenient().when(membershipQuery.findCurrent(CLUB_ID, partnerId)).thenReturn(Optional.empty());
		lenient().when(membershipQuery.findCurrent(partnerClubId, partnerId)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), partnerClubId, partnerId, MemberStatus.ACTIVE,
				LocalDate.of(2026, 1, 1))));
		lenient().when(clubAccess.accessOf(partnerClubId, partnerId)).thenReturn(new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(), Set.of("EVT-13")));
		Event event = givenEvent(EventStatus.APPROVED, Duration.ofDays(-1));
		when(eventRepository.findByIdAndClubId(event.getId(), CLUB_ID)).thenReturn(Optional.of(event));
		EventCoHost coHost = EventCoHost.invite(event.getId(), CLUB_ID, partnerClubId, "CLB Nhảy", "", BOARD_ID, NOW);
		coHost.accept(partnerId, null, NOW);
		when(coHostRepository.findByEventIdAndStatus(event.getId(), EventCoHostStatus.ACCEPTED))
			.thenReturn(List.of(coHost));
		when(eventFunds.find(event.getId()))
			.thenReturn(Optional.of(new EventFundState(UUID.randomUUID(), "SETTLED", true, 0)));

		EventDetailResponse active = eventService.get(CLUB_ID, event.getId(), partnerId);
		assertThat(active.fundStatus()).isEqualTo("SETTLED");
		assertThat(active.allowedActions()).contains("VIEW_FUND").doesNotContain("CLOSE");

		event.close();
		assertThatThrownBy(() -> eventService.get(CLUB_ID, event.getId(), partnerId))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.EVENT_NOT_FOUND));
	}

	@Test
	void closingRecordsRolesOfHostStaffOnly() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.RUN_EVENT), Set.of("EVT-04", "EVT-09")));
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Workshop", "Nội dung",
			NOW.minus(Duration.ofDays(1)), NOW.minus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false,
			EventStatus.APPROVED, BOARD_ID, BOARD_ID, BOARD_ID);
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(event, "id", eventId);
		UUID subLeadId = UUID.randomUUID();
		UUID collaboratorId = UUID.randomUUID();
		EventSubcommittee media = EventSubcommittee.create(eventId, CLUB_ID, "Truyền thông", "", null);
		media.assignLead(subLeadId);
		UUID mediaId = UUID.randomUUID();
		when(eventRepository.findByIdAndClubIdForUpdate(eventId, CLUB_ID)).thenReturn(Optional.of(event));
		when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));
		when(registrationRepository.findActiveByEventId(eventId)).thenReturn(List.of());
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(eventId)).thenReturn(Optional.empty());
		when(subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)).thenReturn(List.of(
			media, EventSubcommittee.create(eventId, CLUB_ID, "Hậu cần", "", null)));
		when(staffRepository.findByEventIdAndLeftAtIsNull(eventId)).thenReturn(List.of(
			EventStaff.join(eventId, mediaId, MEMBER_ID, EventStaffKind.MEMBER, false, NOW),
			EventStaff.join(eventId, mediaId, collaboratorId, EventStaffKind.COLLABORATOR, false, NOW),
			EventStaff.joinCoHost(eventId, mediaId, UUID.randomUUID(), UUID.randomUUID(), false, NOW)));

		when(eventFunds.find(eventId))
			.thenReturn(Optional.of(new EventFundState(UUID.randomUUID(), "SETTLED", true, 0)));

		EventDetailResponse closed = eventService.transition(
			CLUB_ID, eventId, BOARD_ID, new EventTransitionRequest("CLOSE", 0L, null, null));

		assertThat(closed.status()).isEqualTo("CLOSED");
		verify(ledger).recordEventRoles(
			new ActivityRef(CLUB_ID, ContributionRefType.EVENT, eventId, "Workshop"),
			List.of(new EventStaffRole(BOARD_ID, EventRole.EVENT_LEAD),
				new EventStaffRole(subLeadId, EventRole.SUBCOMMITTEE_LEAD),
				new EventStaffRole(MEMBER_ID, EventRole.MEMBER),
				new EventStaffRole(collaboratorId, EventRole.COLLABORATOR)),
			NOW);
	}

	@Test
	void downloadCoverRejectsAnonymousForInternalEvent() {
		Event internal = Event.create(
			CLUB_ID, "CLB Guitar", "Họp nội bộ", "Không mở cho khách",
			NOW.plus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(2)).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng B1", null, 30, null, false, false,
			EventStatus.APPROVED, BOARD_ID, BOARD_ID, BOARD_ID);
		UUID eventId = UUID.randomUUID();
		ReflectionTestUtils.setField(internal, "id", eventId);
		internal.changeCover(UUID.randomUUID());
		when(eventRepository.findById(eventId)).thenReturn(Optional.of(internal));

		assertThatThrownBy(() -> eventService.downloadCover(eventId, null))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.EVENT_NOT_FOUND);
	}

	@Test
	void organizersSeeTheAttendanceTabOnceTheEventIsApproved() {
		mockMember(BOARD_ID,
			new AccessView(Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(), Set.of("EVT-10")));
		mockMember(MEMBER_ID, AccessView.NONE);
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		when(registrationRepository.findActiveByEventId(any())).thenReturn(List.of());
		when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(any())).thenReturn(Optional.empty());
		for (EventStatus status : EventStatus.values()) {
			Event event = Event.create(
				CLUB_ID, "CLB Guitar", "Workshop", "Nội dung",
				NOW.plus(Duration.ofDays(5)), NOW.plus(Duration.ofDays(5)).plus(Duration.ofHours(2)),
				EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false, status, BOARD_ID, BOARD_ID, BOARD_ID);
			UUID eventId = UUID.randomUUID();
			ReflectionTestUtils.setField(event, "id", eventId);
			when(eventRepository.findByIdAndClubId(eventId, CLUB_ID)).thenReturn(Optional.of(event));

			boolean hasSheet = !Set.of(EventStatus.DRAFT, EventStatus.PENDING_APPROVAL, EventStatus.CANCELLED)
				.contains(status);
			List<String> actions = eventService.get(CLUB_ID, eventId, BOARD_ID).allowedActions();
			assertThat(actions.contains("VIEW_ATTENDANCE")).as(status.name()).isEqualTo(hasSheet);
			if (hasSheet) {
				assertThat(actions.getLast()).isEqualTo("VIEW_ATTENDANCE");
				assertThat(eventService.get(CLUB_ID, eventId, MEMBER_ID).allowedActions())
					.doesNotContain("VIEW_ATTENDANCE");
			}
		}
	}

	@Test
	void attendanceCountIsOnlyShownForFinishedEvents() {
		mockMember(BOARD_ID, new AccessView(Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of()));
		Event finished = givenEvent(EventStatus.CLOSED, Duration.ofDays(-4));
		Event upcoming = givenEvent(EventStatus.APPROVED, Duration.ofDays(4));
		when(eventRepository.findByClubIdOrderByStartAtDescIdDesc(CLUB_ID)).thenReturn(List.of(finished, upcoming));
		when(registrationRepository.findActiveByEventIds(any())).thenReturn(List.of());
		when(attendanceCounter.countAttendees(finished.getId())).thenReturn(2);

		var results = eventService.list(CLUB_ID, BOARD_ID, null, null, null, 0, 20).content();
		assertThat(results).filteredOn(item -> item.id().equals(finished.getId()))
			.singleElement().satisfies(item -> assertThat(item.attendedCount()).isEqualTo(2));
		assertThat(results).filteredOn(item -> item.id().equals(upcoming.getId()))
			.singleElement().satisfies(item -> assertThat(item.attendedCount()).isNull());
		verify(attendanceCounter, never()).countAttendees(upcoming.getId());
	}

	@Test
	void onlyProposalsTheViewerCanApproveNeedAttention() {
		mockMember(BOARD_ID, new AccessView(Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"),
			Set.of(PermissionKey.APPROVE_EVENT), Set.of("EVT-05")));
		mockMember(MEMBER_ID, AccessView.NONE);
		Event proposal = givenEvent(EventStatus.PENDING_APPROVAL, Duration.ofDays(5));
		Event moved = givenEvent(EventStatus.REGISTRATION_OPEN, Duration.ofDays(6));
		EventRegistration seat = EventRegistration.forMember(moved.getId(), CLUB_ID, MEMBER_ID,
			EventRegistrationStatus.CONFIRMED, NOW.minusSeconds(100));
		seat.requireReconfirmation(NOW.plus(Duration.ofHours(48)));
		when(eventRepository.findByClubIdOrderByStartAtDescIdDesc(CLUB_ID)).thenReturn(List.of(moved, proposal));
		when(registrationRepository.findActiveByEventIds(any())).thenReturn(List.of(seat));

		assertThat(flaggedEvents(BOARD_ID)).containsExactly(proposal.getId());
		assertThat(flaggedEvents(MEMBER_ID)).isEmpty();
	}

	private List<UUID> flaggedEvents(UUID viewerId) {
		return eventService.list(CLUB_ID, viewerId, null, null, null, 0, 20).content().stream()
			.filter(EventSummaryResponse::actionRequired)
			.map(EventSummaryResponse::id)
			.toList();
	}

	private Event givenEvent(EventStatus status, Duration startsIn) {
		Event event = Event.create(
			CLUB_ID, "CLB Guitar", "Workshop", "Nội dung",
			NOW.plus(startsIn), NOW.plus(startsIn).plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false, status, BOARD_ID, BOARD_ID, BOARD_ID);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		lenient().when(eventRepository.findByIdAndClubIdForUpdate(event.getId(), CLUB_ID))
			.thenReturn(Optional.of(event));
		lenient().when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> {
			Event saved = inv.getArgument(0);
			if (saved.getId() == null) {
				ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
			}
			return saved;
		});
		lenient().when(registrationRepository.findActiveByEventId(any())).thenReturn(List.of());
		lenient().when(scheduleChangeRepository.findTopByEventIdOrderByChangedAtDescIdDesc(any()))
			.thenReturn(Optional.empty());
		lenient().when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm")));
		return event;
	}

	private void mockMember(UUID accountId, AccessView access) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		lenient().when(clubAccess.accessOf(CLUB_ID, accountId)).thenReturn(access);
	}

}
