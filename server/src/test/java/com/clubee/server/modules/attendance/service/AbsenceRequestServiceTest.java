package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.dto.AbsenceDecisionRequest;
import com.clubee.server.modules.attendance.dto.AbsenceRequestRowResponse;
import com.clubee.server.modules.attendance.dto.CreateAbsenceRequestDto;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AbsenceRequestServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MANAGER_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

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
	private AccountDirectory accountDirectory;

	@Mock
	private ClubSettingsQuery clubSettingsQuery;

	@Mock
	private SessionNotices notices;

	private AbsenceRequestService absenceService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(any())).thenReturn(ClubAttendanceSettings.DEFAULTS);
		SessionGuard guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		SessionViewAssembler assembler = new SessionViewAssembler(
			sessionRepository, registrationRepository, absenceRepository, guard, clock);
		absenceService = new AbsenceRequestService(
			sessionRepository, registrationRepository, absenceRepository, guard, assembler, notices, clock);
	}

	@Test
	void submitRejectsAfterStartTime() {
		mockMember(MEMBER_ID, AccessView.NONE);
		Session started = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Buổi tập", "",
			NOW.minusSeconds(60), NOW.plus(Duration.ofHours(2)), "Phòng A", null, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(started, "id", sessionId);
		when(sessionRepository.findByIdAndClubId(sessionId, CLUB_ID)).thenReturn(Optional.of(started));

		assertThatThrownBy(() -> absenceService.submit(
			CLUB_ID, sessionId, MEMBER_ID, new CreateAbsenceRequestDto("Bị ốm đột xuất không tham gia được")))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_TRANSITION);
		verifyNoInteractions(notices);
	}

	@Test
	void decideRejectRequiresNoteAndApproveUpdatesStatus() {
		mockMember(MANAGER_ID, new AccessView(
			Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"), Set.of(PermissionKey.MANAGE_SESSIONS)));
		Session session = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Buổi tập", "",
			NOW.plus(Duration.ofHours(5)), NOW.plus(Duration.ofHours(7)), "Phòng A", null, null, MANAGER_ID);
		UUID sessionId = UUID.randomUUID();
		ReflectionTestUtils.setField(session, "id", sessionId);

		AbsenceRequest req = AbsenceRequest.submit(sessionId, CLUB_ID, MEMBER_ID, "Trùng lịch thi giữa kỳ");
		UUID reqId = UUID.randomUUID();
		ReflectionTestUtils.setField(req, "id", reqId);

		when(sessionRepository.findByIdAndClubId(sessionId, CLUB_ID)).thenReturn(Optional.of(session));
		when(absenceRepository.findByIdAndSessionIdAndClubId(reqId, sessionId, CLUB_ID)).thenReturn(Optional.of(req));

		when(absenceRepository.findBySessionIdOrderByCreatedAtDescIdDesc(sessionId)).thenReturn(List.of(req));
		assertThat(absenceService.list(CLUB_ID, sessionId, MANAGER_ID)).singleElement()
			.satisfies(row -> assertThat(row.actionRequired()).isTrue());

		assertThatThrownBy(() -> absenceService.decide(
			CLUB_ID, sessionId, reqId, MANAGER_ID, new AbsenceDecisionRequest("REJECT", "", 0L)))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);

		when(absenceRepository.save(any(AbsenceRequest.class))).thenAnswer(inv -> inv.getArgument(0));
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			MEMBER_ID, new PersonName(MEMBER_ID, "Lê Hà"),
			MANAGER_ID, new PersonName(MANAGER_ID, "Nguyễn Anh")));

		AbsenceRequestRowResponse approved = absenceService.decide(
			CLUB_ID, sessionId, reqId, MANAGER_ID, new AbsenceDecisionRequest("APPROVE", "Đã xác nhận", 0L));
		assertThat(approved.status()).isEqualTo("APPROVED");
		verify(notices).absenceDecided(session, req);
		assertThat(approved.allowedActions()).isEmpty();
		assertThat(approved.actionRequired()).isFalse();
	}

	private void mockMember(UUID accountId, AccessView access) {
		when(membershipQuery.findCurrent(eq(CLUB_ID), eq(accountId)))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, CLUB_ID, accountId, MemberStatus.ACTIVE, access);
	}

}
