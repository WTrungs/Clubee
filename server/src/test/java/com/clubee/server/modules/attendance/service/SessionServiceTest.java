package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.dto.CancelSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionSeriesResponse;
import com.clubee.server.modules.attendance.dto.RecurrenceInput;
import com.clubee.server.modules.attendance.dto.SessionDetailResponse;
import com.clubee.server.modules.attendance.dto.SessionSummaryResponse;
import com.clubee.server.modules.attendance.dto.UpdateSessionRequest;
import com.clubee.server.modules.attendance.entity.RecurrenceFrequency;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.PendingAbsences;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.club.api.NewActivityGate;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
import java.time.Clock;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private SessionRepository sessionRepository;

	@Mock
	private SessionRegistrationRepository registrationRepository;

	@Mock
	private AbsenceRequestRepository absenceRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private NewActivityGate activityGate;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@Mock
	private SessionNotices notices;

	private SessionService sessionService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(any())).thenReturn(ClubAttendanceSettings.DEFAULTS);
		SessionGuard guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		SessionViewAssembler assembler = new SessionViewAssembler(
			sessionRepository, registrationRepository, absenceRepository, guard, clock);
		sessionService = new SessionService(
			sessionRepository, registrationRepository, guard, assembler, notices, activityGate, clock);
	}

	@Test
	void createSingleSessionAndReturnsAllowedActions() {
		mockManager();
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> {
			Session s = inv.getArgument(0);
			ReflectionTestUtils.setField(s, "id", UUID.randomUUID());
			return s;
		});
		when(registrationRepository.findActive(any(), eq(MANAGER_ID))).thenReturn(Optional.empty());
		when(absenceRepository.findNonWithdrawnByAccount(any(), eq(MANAGER_ID))).thenReturn(List.of());
		when(absenceRepository.countBySessionIdAndStatus(any(), any())).thenReturn(0L);

		SessionDetailResponse detail = sessionService.create(CLUB_ID, MANAGER_ID, new CreateSessionRequest(
			"CLUB", null, "Sinh hoạt tuần 12", "Tập đệm hát",
			NOW.plusSeconds(7200), NOW.plusSeconds(14400), "Phòng A203", null, null));

		assertThat(detail.title()).isEqualTo("Sinh hoạt tuần 12");
		verify(notices).created(any(Session.class), eq(MANAGER_ID));
		assertThat(detail.allowedActions()).contains("VIEW_ATTENDANCE", "VIEW_ABSENCE_REQUESTS", "EDIT", "CANCEL", "REQUEST_ABSENCE");
	}

	@Test
	void createWeeklySeriesGeneratesExpectedSessions() {
		mockManager();
		when(sessionRepository.saveAll(anyList())).thenAnswer(inv -> {
			List<Session> items = inv.getArgument(0);
			items.forEach(s -> ReflectionTestUtils.setField(s, "id", UUID.randomUUID()));
			return items;
		});

		CreateSessionSeriesResponse response = sessionService.createSeries(CLUB_ID, MANAGER_ID, new CreateSessionSeriesRequest(
			"CLUB", null, "Sinh hoạt định kỳ", "Luyện tập hằng tuần",
			Instant.parse("2026-11-14T11:00:00Z"), Instant.parse("2026-11-14T13:00:00Z"),
			"Sân B", 20, Instant.parse("2026-11-13T11:00:00Z"),
			new RecurrenceInput("WEEKLY", LocalDate.of(2026, 11, 28))));

		assertThat(response.seriesId()).isNotNull();
		assertThat(response.sessions()).hasSize(3);
		assertThat(response.sessions().get(0).series().index()).isEqualTo(1);
		assertThat(response.sessions().get(2).series().index()).isEqualTo(3);
		verify(notices).seriesCreated(argThat(sessions -> sessions.size() == 3), eq(RecurrenceFrequency.WEEKLY),
			eq(MANAGER_ID));
		verifyNoMoreInteractions(notices);
	}

	@Test
	void monthlyRecurrenceSkipsMonthsWithoutDay31() {
		List<LocalDate> days = SessionRecurrence.generateDays(
			LocalDate.of(2026, 1, 31), RecurrenceFrequency.MONTHLY, LocalDate.of(2026, 5, 31));
		assertThat(days).containsExactly(
			LocalDate.of(2026, 1, 31),
			LocalDate.of(2026, 3, 31),
			LocalDate.of(2026, 5, 31));
	}

	@Test
	void cancelRequiresReasonAndChecksVersion() {
		mockManager();
		Session session = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Buổi họp", "",
			NOW.plusSeconds(7200), NOW.plusSeconds(14400), "Phòng B", null, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(session, "id", sessionId);
		ReflectionTestUtils.setField(session, "version", 2L);
		when(sessionRepository.findByIdAndClubIdForUpdate(sessionId, CLUB_ID)).thenReturn(Optional.of(session));

		assertThatThrownBy(() -> sessionService.cancel(CLUB_ID, sessionId, MANAGER_ID, new CancelSessionRequest("Mưa lớn không họp được", 1L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);

		assertThatThrownBy(() -> sessionService.cancel(CLUB_ID, sessionId, MANAGER_ID, new CancelSessionRequest("ngắn", 2L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);
		verifyNoInteractions(notices);

		when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));
		sessionService.cancel(
			CLUB_ID, sessionId, MANAGER_ID, new CancelSessionRequest("Mưa lớn không họp được", 2L));
		verify(notices).cancelled(session, MANAGER_ID);
	}

	@Test
	void onlyANewTimeOrPlaceIsAnnounced() {
		mockManager();
		Session session = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Buổi họp", "",
			NOW.plusSeconds(7200), NOW.plusSeconds(14400), "Phòng B", null, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(session, "id", sessionId);
		when(sessionRepository.findByIdAndClubIdForUpdate(sessionId, CLUB_ID)).thenReturn(Optional.of(session));
		when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));
		when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));

		sessionService.update(CLUB_ID, sessionId, MANAGER_ID, update("Họp kế hoạch", "Phòng B", 7200));
		verifyNoInteractions(notices);

		sessionService.update(CLUB_ID, sessionId, MANAGER_ID, update("Họp kế hoạch", "Phòng C", 7200));
		sessionService.update(CLUB_ID, sessionId, MANAGER_ID, update("Họp kế hoạch", "Phòng C", 9000));
		verify(notices, times(2)).moved(session, MANAGER_ID);
	}

	@Test
	void listCountsPendingAbsencesOfSessionsTheViewerReviews() {
		mockManager();
		Session open = given("Đang mở", MANAGER_ID);
		Session closed = given("Đã chốt", MANAGER_ID);
		closed.closeAttendance(MANAGER_ID, NOW);
		Session cancelled = given("Đã hủy", MANAGER_ID);
		cancelled.cancel(MANAGER_ID, NOW, "Hết phòng");
		when(sessionRepository.searchUpcoming(any(), any(), any(), any(), any(), any()))
			.thenReturn(new PageImpl<>(List.of(open, closed, cancelled)));
		when(absenceRepository.countPendingBySession(List.of(open.getId())))
			.thenReturn(List.of(new PendingAbsences(open.getId(), 2)));

		assertThat(actionCounts(MANAGER_ID)).containsExactly(2, 0, 0);
	}

	@Test
	void plainMemberOnlyCountsAbsencesOfSessionsTheyCreated() {
		UUID memberId = UUID.randomUUID();
		when(membershipQuery.findCurrent(CLUB_ID, memberId)).thenReturn(Optional.of(new MembershipView(
			UUID.randomUUID(), CLUB_ID, memberId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, memberId, Standings.member(CLUB_ID, MemberStatus.ACTIVE));
		Session mine = given("Tôi tạo", memberId);
		Session other = given("Người khác tạo", MANAGER_ID);
		when(sessionRepository.searchUpcoming(any(), any(), any(), any(), any(), any()))
			.thenReturn(new PageImpl<>(List.of(mine, other)));
		when(absenceRepository.countPendingBySession(List.of(mine.getId())))
			.thenReturn(List.of(new PendingAbsences(mine.getId(), 1)));

		assertThat(actionCounts(memberId)).containsExactly(1, 0);
	}

	private List<Integer> actionCounts(UUID viewerId) {
		return sessionService.list(CLUB_ID, viewerId, "UPCOMING", null, null, null, 0, 20).content().stream()
			.map(SessionSummaryResponse::actionCount)
			.toList();
	}

	private static Session given(String title, UUID creatorId) {
		Session session = Session.create(CLUB_ID, SessionScopeType.CLUB, null, null, title, "", NOW.plusSeconds(7200),
			NOW.plusSeconds(14400), "Phòng A203", null, null, creatorId);
		ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
		return session;
	}

	private static UpdateSessionRequest update(String title, String location, long startsIn) {
		return new UpdateSessionRequest(title, "", NOW.plusSeconds(startsIn), NOW.plusSeconds(14400), location, null,
			null, 0L);
	}

	private void mockManager() {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, MANAGER_ID))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, MANAGER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, MANAGER_ID, Standings.board(CLUB_ID));
	}

}
