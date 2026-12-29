package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionAttendanceRecord;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.SessionAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionQrServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-11-10T10:50:00Z");

	@Mock
	private SessionRepository sessionRepository;

	@Mock
	private SessionAttendanceRecordRepository recordRepository;

	@Mock
	private SessionRegistrationRepository registrationRepository;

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

	private SessionQrService qrService;

	private SessionGuard guard;

	private Clock clock;

	@BeforeEach
	void setUp() {
		clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID)).thenReturn(ClubAttendanceSettings.DEFAULTS);
		guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		qrService = new SessionQrService(
			sessionRepository, recordRepository, registrationRepository, guard, clubSummaryProvider, clock, "test-qr-secret", false);
	}

	@Test
	void currentCodeAndCheckInHandlesPresentDuplicateAndExpired() {
		mockMember(MANAGER_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS)));
		mockMember(MEMBER_ID, AccessView.NONE);
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));

		Session session = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Sinh hoạt tuần 12", "",
			NOW.plus(Duration.ofMinutes(10)), NOW.plus(Duration.ofHours(2)), "Phòng A", null, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(session, "id", sessionId);
		when(sessionRepository.findByIdAndClubId(sessionId, CLUB_ID)).thenReturn(Optional.of(session));
		when(sessionRepository.findByIdAndClubIdForUpdate(sessionId, CLUB_ID)).thenReturn(Optional.of(session));
		when(recordRepository.findBySessionIdAndAccountId(sessionId, MEMBER_ID)).thenReturn(Optional.empty());
		when(recordRepository.save(any(SessionAttendanceRecord.class))).thenAnswer(inv -> inv.getArgument(0));

		AttendanceCodeResponse code = qrService.currentCode(CLUB_ID, sessionId, MANAGER_ID);
		assertThat(code.refreshSeconds()).isEqualTo(30);
		assertThat(code.payload()).startsWith("clubee://attendance?type=SESSION&club=" + CLUB_ID + "&id=" + sessionId + "&code=");
		String rawCode = code.payload().substring(code.payload().lastIndexOf("&code=") + 6);

		AttendanceCheckInResponse first = qrService.checkIn(
			CLUB_ID, sessionId, MEMBER_ID, new AttendanceCheckInRequest(rawCode, null));
		assertThat(first.status()).isEqualTo("PRESENT");
		assertThat(first.alreadyRecorded()).isFalse();

		ArgumentCaptor<SessionAttendanceRecord> savedCaptor = ArgumentCaptor.forClass(SessionAttendanceRecord.class);
		verify(recordRepository).save(savedCaptor.capture());
		assertThat(savedCaptor.getValue().isExtra()).isFalse();

		when(recordRepository.findBySessionIdAndAccountId(sessionId, MEMBER_ID))
			.thenReturn(Optional.of(SessionAttendanceRecord.record(
				sessionId, CLUB_ID, MEMBER_ID, AttendanceStatus.PRESENT, AttendanceMethod.QR, NOW, MEMBER_ID, false)));
		AttendanceCheckInResponse second = qrService.checkIn(
			CLUB_ID, sessionId, MEMBER_ID, new AttendanceCheckInRequest(rawCode, null));
		assertThat(second.alreadyRecorded()).isTrue();

		long oldBucket = (NOW.getEpochSecond() / 30) - 3;
		String expiredCode = qrService.generateCode(CLUB_ID, sessionId, oldBucket);
		assertThatThrownBy(() -> qrService.checkIn(
			CLUB_ID, sessionId, MEMBER_ID, new AttendanceCheckInRequest(expiredCode, null)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.QR_EXPIRED);

		assertThatThrownBy(() -> qrService.checkIn(
			CLUB_ID, sessionId, MEMBER_ID, new AttendanceCheckInRequest("WRONG-CODE", null)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_QR_CODE);
	}

	@Test
	void checkInMarksWalkInAsExtraAndUsesClubSettings() {
		mockMember(MANAGER_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS)));
		mockMember(MEMBER_ID, AccessView.NONE);
		when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID))
			.thenReturn(new ClubAttendanceSettings(24, 30, 60, 48));
		when(membershipQuery.findWorkingByClub(CLUB_ID)).thenReturn(List.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));

		Session limited = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Workshop", "",
			NOW.plus(Duration.ofMinutes(25)), NOW.plus(Duration.ofHours(2)), "Phòng B", 10, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(limited, "id", sessionId);
		when(sessionRepository.findByIdAndClubId(sessionId, CLUB_ID)).thenReturn(Optional.of(limited));
		when(sessionRepository.findByIdAndClubIdForUpdate(sessionId, CLUB_ID)).thenReturn(Optional.of(limited));
		when(registrationRepository.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(sessionId, RegistrationStatus.CONFIRMED))
			.thenReturn(List.of());
		when(recordRepository.findBySessionIdAndAccountId(sessionId, MEMBER_ID)).thenReturn(Optional.empty());
		when(recordRepository.save(any(SessionAttendanceRecord.class))).thenAnswer(inv -> inv.getArgument(0));

		AttendanceCodeResponse code = qrService.currentCode(CLUB_ID, sessionId, MANAGER_ID);
		assertThat(code.refreshSeconds()).isEqualTo(60);
		String rawCode = code.payload().substring(code.payload().lastIndexOf("&code=") + 6);

		qrService.checkIn(CLUB_ID, sessionId, MEMBER_ID, new AttendanceCheckInRequest(rawCode, null));

		ArgumentCaptor<SessionAttendanceRecord> savedCaptor = ArgumentCaptor.forClass(SessionAttendanceRecord.class);
		verify(recordRepository).save(savedCaptor.capture());
		assertThat(savedCaptor.getValue().isExtra()).isTrue();
	}

	@Test
	void requiresQrSecretWhenConfiguredForProd() {
		assertThatThrownBy(() -> new SessionQrService(
			sessionRepository, recordRepository, registrationRepository, guard, clubSummaryProvider, clock, "", true))
			.isInstanceOf(IllegalStateException.class);
	}

	private void mockMember(UUID accountId, AccessView access) {
		when(membershipQuery.findCurrent(CLUB_ID, accountId))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, CLUB_ID, accountId, MemberStatus.ACTIVE, access);
	}

}
