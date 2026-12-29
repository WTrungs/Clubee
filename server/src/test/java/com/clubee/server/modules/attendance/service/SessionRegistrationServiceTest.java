package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.entity.RegistrationStatus;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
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
import com.clubee.server.modules.org.api.Standings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionRegistrationServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID MEMBER_A = UUID.randomUUID();

	private static final UUID MEMBER_B = UUID.randomUUID();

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

	private SessionRegistrationService registrationService;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(any())).thenReturn(ClubAttendanceSettings.DEFAULTS);
		SessionGuard guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		SessionViewAssembler assembler = new SessionViewAssembler(
			sessionRepository, registrationRepository, absenceRepository, guard, clock);
		registrationService = new SessionRegistrationService(
			sessionRepository, registrationRepository, guard, assembler, notices, clock);
	}

	@Test
	void registerWaitlistsWhenFullAndRejectsDuplicate() {
		mockMember(MEMBER_A);
		Session session = limitedSession(NOW.plus(Duration.ofDays(3)), 1);
		when(sessionRepository.findByIdAndClubIdForUpdate(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));
		when(registrationRepository.findActive(session.getId(), MEMBER_A)).thenReturn(Optional.empty());
		when(registrationRepository.countBySessionIdAndStatus(session.getId(), RegistrationStatus.CONFIRMED)).thenReturn(1L);
		when(registrationRepository.countBySessionIdAndStatus(session.getId(), RegistrationStatus.WAITLISTED)).thenReturn(1L);
		when(absenceRepository.findNonWithdrawnByAccount(session.getId(), MEMBER_A)).thenReturn(List.of());
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(session.getCreatedBy(), new PersonName(session.getCreatedBy(), "Anh")));

		registrationService.register(CLUB_ID, session.getId(), MEMBER_A);

		ArgumentCaptor<SessionRegistration> captor = ArgumentCaptor.forClass(SessionRegistration.class);
		verify(registrationRepository).save(captor.capture());
		assertThat(captor.getValue().getStatus()).isEqualTo(RegistrationStatus.WAITLISTED);

		when(registrationRepository.findActive(session.getId(), MEMBER_A))
			.thenReturn(Optional.of(captor.getValue()));
		assertThatThrownBy(() -> registrationService.register(CLUB_ID, session.getId(), MEMBER_A))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.ALREADY_REGISTERED);
	}

	@Test
	void cancelPromotesFirstWaitlistedAndBlocksPastDeadline() {
		mockMember(MEMBER_A);
		Session session = limitedSession(NOW.plus(Duration.ofDays(3)), 1);
		SessionRegistration confirmed = SessionRegistration.create(
			session.getId(), CLUB_ID, MEMBER_A, RegistrationStatus.CONFIRMED, NOW.minusSeconds(600));
		UUID regId = UUID.randomUUID();
		ReflectionTestUtils.setField(confirmed, "id", regId);

		SessionRegistration waitlisted = SessionRegistration.create(
			session.getId(), CLUB_ID, MEMBER_B, RegistrationStatus.WAITLISTED, NOW.minusSeconds(300));
		ReflectionTestUtils.setField(waitlisted, "id", UUID.randomUUID());

		when(sessionRepository.findByIdAndClubIdForUpdate(session.getId(), CLUB_ID)).thenReturn(Optional.of(session));
		when(registrationRepository.findByIdAndSessionIdAndClubId(regId, session.getId(), CLUB_ID))
			.thenReturn(Optional.of(confirmed));
		when(registrationRepository.countBySessionIdAndStatus(session.getId(), RegistrationStatus.CONFIRMED)).thenReturn(0L);
		when(registrationRepository.findBySessionIdAndStatusOrderByRegisteredAtAscIdAsc(session.getId(), RegistrationStatus.WAITLISTED))
			.thenReturn(List.of(waitlisted));
		when(registrationRepository.findActive(session.getId(), MEMBER_A)).thenReturn(Optional.empty());
		when(absenceRepository.findNonWithdrawnByAccount(session.getId(), MEMBER_A)).thenReturn(List.of());
		when(accountDirectory.namesOf(any())).thenReturn(Map.of(session.getCreatedBy(), new PersonName(session.getCreatedBy(), "Anh")));

		registrationService.cancel(CLUB_ID, session.getId(), regId, MEMBER_A);

		assertThat(confirmed.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
		assertThat(waitlisted.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
		assertThat(waitlisted.getPromotedAt()).isEqualTo(NOW);
		verify(notices).promoted(session, MEMBER_B, MEMBER_A);

		Session soonSession = limitedSession(NOW.plus(Duration.ofHours(6)), 1);
		SessionRegistration soonReg = SessionRegistration.create(
			soonSession.getId(), CLUB_ID, MEMBER_A, RegistrationStatus.CONFIRMED, NOW.minusSeconds(600));
		UUID soonRegId = UUID.randomUUID();
		ReflectionTestUtils.setField(soonReg, "id", soonRegId);
		when(sessionRepository.findByIdAndClubIdForUpdate(soonSession.getId(), CLUB_ID)).thenReturn(Optional.of(soonSession));
		when(registrationRepository.findByIdAndSessionIdAndClubId(soonRegId, soonSession.getId(), CLUB_ID))
			.thenReturn(Optional.of(soonReg));

		assertThatThrownBy(() -> registrationService.cancel(CLUB_ID, soonSession.getId(), soonRegId, MEMBER_A))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.CANCEL_DEADLINE_PASSED);
	}

	private Session limitedSession(Instant startAt, int capacity) {
		Session s = Session.create(
			CLUB_ID, SessionScopeType.CLUB, null, null, "Workshop", "",
			startAt, startAt.plus(Duration.ofHours(2)), "Phòng C", capacity, null, UUID.randomUUID());
		ReflectionTestUtils.setField(s, "id", UUID.randomUUID());
		return s;
	}

	private void mockMember(UUID accountId) {
		when(membershipQuery.findCurrent(eq(CLUB_ID), eq(accountId)))
			.thenReturn(Optional.of(new MembershipView(
				UUID.randomUUID(), CLUB_ID, accountId, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, accountId, Standings.member(CLUB_ID, MemberStatus.ACTIVE));
	}

}
