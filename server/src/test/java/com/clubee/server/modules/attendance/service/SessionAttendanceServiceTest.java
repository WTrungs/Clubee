package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.dto.AttendanceRowResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.AbsenceRequestStatus;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceChange;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceChangeRepository;
import com.clubee.server.modules.attendance.repository.SessionAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.Standings;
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
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionAttendanceServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID CREATOR_ID = UUID.randomUUID();

	private static final UUID BOARD_ID = UUID.randomUUID();

	private static final UUID MEMBER_EXCUSED = UUID.randomUUID();

	private static final UUID MEMBER_ABSENT = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T11:00:00Z");

	@Mock
	private SessionRepository sessionRepository;

	@Mock
	private SessionAttendanceRecordRepository recordRepository;

	@Mock
	private SessionAttendanceChangeRepository changeRepository;

	@Mock
	private SessionRegistrationRepository registrationRepository;

	@Mock
	private AbsenceRequestRepository absenceRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@Mock
	private ContributionLedger ledger;

	@Mock
	private AttendanceEdits edits;

	private SessionAttendanceService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID)).thenReturn(ClubAttendanceSettings.DEFAULTS);
		SessionGuard guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		service = new SessionAttendanceService(
			sessionRepository, recordRepository, changeRepository, registrationRepository, absenceRepository, guard,
			new AttendancePoints(ledger), edits, clock);
	}

	@Test
	void closeAttendanceMarksExcusedAndAbsentAndLocksSession() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS), Set.of("ATT-01", "ATT-07")));
		Session session = sessionStartingAt(NOW.minus(Duration.ofMinutes(5)), BOARD_ID);
		when(sessionRepository.findByIdAndClubIdForUpdate(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, BOARD_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1)),
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_EXCUSED, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1)),
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_ABSENT, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));

		AbsenceRequest approved = AbsenceRequest.submit(session.getId(), CLUB_ID, MEMBER_EXCUSED, "Bận thi cuối kỳ");
		approved.approve(BOARD_ID, NOW.minusSeconds(3600), null);
		when(absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(session.getId())).thenReturn(List.of(approved));
		SessionAttendanceRecord late = SessionAttendanceRecord.record(session.getId(), CLUB_ID, BOARD_ID,
			AttendanceStatus.LATE, AttendanceMethod.QR, NOW, BOARD_ID, false);
		ReflectionTestUtils.setField(late, "id", UUID.randomUUID());
		when(recordRepository.findBySessionId(session.getId())).thenReturn(List.of(late));
		when(recordRepository.save(any(SessionAttendanceRecord.class))).thenAnswer(inv -> inv.getArgument(0));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm"),
			MEMBER_EXCUSED, new PersonName(MEMBER_EXCUSED, "Lan"),
			MEMBER_ABSENT, new PersonName(MEMBER_ABSENT, "Minh")));

		AttendanceSheetResponse sheet = service.closeAttendance(
			CLUB_ID, session.getId(), BOARD_ID, new CloseAttendanceRequest("CLOSE", 0L, null));

		assertThat(session.isAttendanceClosed()).isTrue();
		assertThat(session.getAttendanceClosedAt()).isEqualTo(NOW);
		assertThat(session.getAttendanceClosedBy()).isEqualTo(BOARD_ID);
		assertThat(sheet.closedAt()).isEqualTo(NOW);

		ArgumentCaptor<SessionAttendanceRecord> captor = ArgumentCaptor.forClass(SessionAttendanceRecord.class);
		verify(recordRepository, times(2)).save(captor.capture());
		assertThat(captor.getAllValues())
			.extracting(SessionAttendanceRecord::getAccountId, SessionAttendanceRecord::getStatus, SessionAttendanceRecord::isExtra)
			.containsExactlyInAnyOrder(
				org.assertj.core.groups.Tuple.tuple(MEMBER_EXCUSED, AttendanceStatus.EXCUSED, false),
				org.assertj.core.groups.Tuple.tuple(MEMBER_ABSENT, AttendanceStatus.ABSENT, false));
		verify(ledger).recordAttendance(refOf(session), null, Map.of(BOARD_ID, AttendanceMark.LATE,
			MEMBER_EXCUSED, AttendanceMark.EXCUSED, MEMBER_ABSENT, AttendanceMark.ABSENT), NOW);
	}

	@Test
	void editClosedAttendanceRequiresReasonEnforcesEditWindowAndRecordsHistory() {
		mockMember(CREATOR_ID, AccessView.NONE);
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS), Set.of("ATT-01", "ATT-07")));
		when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID))
			.thenReturn(new ClubAttendanceSettings(24, 15, 30, 12));

		Session session = sessionStartingAt(NOW.minus(Duration.ofHours(20)), CREATOR_ID);
		session.closeAttendance(CREATOR_ID, NOW.minus(Duration.ofHours(13)));
		when(sessionRepository.findByIdAndClubIdForUpdate(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_ABSENT, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));

		SessionAttendanceRecord record = SessionAttendanceRecord.record(
			session.getId(), CLUB_ID, MEMBER_ABSENT, AttendanceStatus.ABSENT, AttendanceMethod.MANUAL,
			NOW.minus(Duration.ofHours(13)), CREATOR_ID, false);
		UUID recordId = UUID.randomUUID();
		ReflectionTestUtils.setField(record, "id", recordId);
		when(recordRepository.findBySessionIdAndAccountId(session.getId(), MEMBER_ABSENT)).thenReturn(Optional.of(record));

		assertThatThrownBy(() -> service.markOrEdit(
			CLUB_ID, session.getId(), MEMBER_ABSENT, CREATOR_ID,
			new MarkAttendanceRequest("PRESENT", 1L, "Quên quét mã QR lúc vào", null)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);

		assertThatThrownBy(() -> service.markOrEdit(
			CLUB_ID, session.getId(), MEMBER_ABSENT, BOARD_ID,
			new MarkAttendanceRequest("PRESENT", 1L, "ngắn", null)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);

		when(recordRepository.saveAndFlush(any(SessionAttendanceRecord.class))).thenAnswer(inv -> inv.getArgument(0));
		when(changeRepository.save(any(SessionAttendanceChange.class))).thenAnswer(inv -> inv.getArgument(0));
		when(changeRepository.findByRecordIdInOrderByChangedAtAscIdAsc(List.of(recordId))).thenReturn(List.of(
			SessionAttendanceChange.of(recordId, BOARD_ID, NOW, AttendanceStatus.ABSENT, AttendanceStatus.PRESENT,
				"Có mặt nhưng điện thoại hết pin")));
		when(absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(session.getId())).thenReturn(List.of());
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			BOARD_ID, new PersonName(BOARD_ID, "Chủ nhiệm"),
			MEMBER_ABSENT, new PersonName(MEMBER_ABSENT, "Minh")));

		AttendanceRowResponse updated = service.markOrEdit(
			CLUB_ID, session.getId(), MEMBER_ABSENT, BOARD_ID,
			new MarkAttendanceRequest("PRESENT", 1L, "Có mặt nhưng điện thoại hết pin", null));

		assertThat(updated.record().status()).isEqualTo("PRESENT");
		assertThat(updated.record().changes()).hasSize(1);
		assertThat(updated.record().changes().getFirst().from()).isEqualTo("ABSENT");
		assertThat(updated.record().changes().getFirst().to()).isEqualTo("PRESENT");
		assertThat(updated.record().changes().getFirst().reason()).isEqualTo("Có mặt nhưng điện thoại hết pin");
		verify(changeRepository).save(any(SessionAttendanceChange.class));
		verify(ledger).recordAttendanceEdit(refOf(session), null, MEMBER_ABSENT, AttendanceMark.ABSENT,
			AttendanceMark.PRESENT, NOW.minus(Duration.ofHours(13)), NOW);
		verify(edits).edited(session, MEMBER_ABSENT, new AttendanceEdits.Edit(recordId, AttendanceStatus.ABSENT,
			AttendanceStatus.PRESENT, "Có mặt nhưng điện thoại hết pin", BOARD_ID));
	}

	@Test
	void sheetOffersExportWithinTheScopeOfTheSession() {
		mockMember(CREATOR_ID, AccessView.NONE);
		UUID departmentId = UUID.randomUUID();
		Session session = Session.create(CLUB_ID, SessionScopeType.DEPARTMENT, departmentId, null, "Họp ban", "",
			NOW.minus(Duration.ofMinutes(5)), NOW.plus(Duration.ofHours(1)), "Phòng B", null, null, CREATOR_ID);
		ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
		when(sessionRepository.findByIdAndClubId(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));

		assertThat(service.getSheet(CLUB_ID, session.getId(), CREATOR_ID, null, null, 0, 50).allowedActions())
			.containsExactly("MARK", "SHOW_QR", "CLOSE");

		Standings.given(clubAccess, CREATOR_ID, Standings.inDepartment(CLUB_ID, departmentId, Permission.ATT_08));
		assertThat(service.getSheet(CLUB_ID, session.getId(), CREATOR_ID, null, null, 0, 50).allowedActions())
			.containsExactly("MARK", "SHOW_QR", "CLOSE", "EXPORT");
		session.closeAttendance(CREATOR_ID, NOW.minus(Duration.ofDays(30)));
		assertThat(service.getSheet(CLUB_ID, session.getId(), CREATOR_ID, null, null, 0, 50).allowedActions())
			.containsExactly("EXPORT");
	}

	@Test
	void fullSheetIsNotCutIntoPages() {
		mockMember(BOARD_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS)));
		Session session = sessionStartingAt(NOW.minus(Duration.ofMinutes(5)), BOARD_ID);
		when(sessionRepository.findByIdAndClubId(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(Stream.generate(UUID::randomUUID).limit(230)
			.map(id -> new MembershipView(UUID.randomUUID(), CLUB_ID, id, MemberStatus.ACTIVE,
				LocalDate.of(2026, 1, 1)))
			.toList());

		assertThat(service.fullSheet(session, BOARD_ID).rows().content()).hasSize(230);
		assertThat(service.getSheet(CLUB_ID, session.getId(), BOARD_ID, null, null, 1, 5000).rows())
			.satisfies(page -> {
				assertThat(page.size()).isEqualTo(200);
				assertThat(page.content()).hasSize(30);
				assertThat(page.totalPages()).isEqualTo(2);
			});
	}

	private static ActivityRef refOf(Session session) {
		return new ActivityRef(CLUB_ID, ContributionRefType.SESSION, session.getId(), "Sinh hoạt tuần");
	}

	private Session sessionStartingAt(Instant startAt, UUID createdBy) {
		Session session = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Sinh hoạt tuần", "",
			startAt, startAt.plus(Duration.ofHours(2)), "Phòng A", null, null, createdBy);
		ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
		return session;
	}

	private void mockMember(UUID accountId, AccessView access) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, CLUB_ID, accountId, MemberStatus.ACTIVE, access);
	}

}
