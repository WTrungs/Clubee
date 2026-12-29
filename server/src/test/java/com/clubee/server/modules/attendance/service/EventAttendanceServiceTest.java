package com.clubee.server.modules.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInResponse;
import com.clubee.server.modules.attendance.dto.AttendanceCodeResponse;
import com.clubee.server.modules.attendance.dto.AttendanceSheetResponse;
import com.clubee.server.modules.attendance.dto.CloseAttendanceRequest;
import com.clubee.server.modules.attendance.dto.GuestCheckInRequest;
import com.clubee.server.modules.attendance.dto.GuestRegistrationRowResponse;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.entity.AttendanceMethod;
import com.clubee.server.modules.attendance.entity.AttendanceStatus;
import com.clubee.server.modules.attendance.entity.EventAttendanceDay;
import com.clubee.server.modules.attendance.entity.EventAttendanceRecord;
import com.clubee.server.modules.attendance.entity.EventGuestCheckIn;
import com.clubee.server.modules.attendance.repository.EventAttendanceChangeRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceDayRepository;
import com.clubee.server.modules.attendance.repository.EventAttendanceRecordRepository;
import com.clubee.server.modules.attendance.repository.EventGuestCheckInRepository;
import com.clubee.server.modules.club.api.ClubAttendanceSettings;
import com.clubee.server.modules.club.api.ClubSettingsQuery;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.event.api.EventAttendanceInfo;
import com.clubee.server.modules.event.api.EventAttendanceQuery;
import com.clubee.server.modules.event.api.EventGuestSummary;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.MemberDepartments;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EventAttendanceServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID EVENT_ID = UUID.randomUUID();

	private static final UUID LEAD_ID = UUID.randomUUID();

	private static final UUID MEMBER_ID = UUID.randomUUID();

	private static final Instant START = Instant.parse("2026-11-10T02:00:00Z");

	private static final Instant NOW = Instant.parse("2026-11-10T01:55:00Z");

	@Mock
	private EventAttendanceQuery eventQuery;

	@Mock
	private EventAttendanceDayRepository dayRepository;

	@Mock
	private EventAttendanceRecordRepository recordRepository;

	@Mock
	private EventAttendanceChangeRepository changeRepository;

	@Mock
	private EventGuestCheckInRepository guestCheckInRepository;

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

	private EventAttendanceService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));
		lenient().when(clubSettingsQuery.attendanceSettingsOf(CLUB_ID)).thenReturn(ClubAttendanceSettings.DEFAULTS);
		SessionGuard guard = new SessionGuard(membershipQuery, clubAccess, accountDirectory, clubSettingsQuery,
			mock(DepartmentQuery.class), mock(MemberDepartments.class));
		service = new EventAttendanceService(
			eventQuery, dayRepository, recordRepository, changeRepository, guestCheckInRepository,
			guard, new AttendancePoints(ledger), edits, clock, "test-secret", false);
		lenient().when(membershipQuery.findCurrent(CLUB_ID, LEAD_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, LEAD_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		lenient().when(membershipQuery.findCurrent(CLUB_ID, MEMBER_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, MEMBER_ID, MemberStatus.ACTIVE, LocalDate.of(2026, 1, 1))));
		Standings.given(clubAccess, LEAD_ID, Standings.board(CLUB_ID));
		lenient().when(accountDirectory.namesOf(any())).thenReturn(Map.of(
			LEAD_ID, new PersonName(LEAD_ID, "Trưởng BTC"),
			MEMBER_ID, new PersonName(MEMBER_ID, "Thành viên A")));
	}

	@Test
	void multiDayQrCheckInGuestCheckInAndCloseFlow() {
		EventAttendanceInfo info = new EventAttendanceInfo(
			EVENT_ID, CLUB_ID, "CLB Guitar", "Festival 2 ngày",
			START, START.plus(Duration.ofDays(1)).plus(Duration.ofHours(3)),
			"Hội trường A", "ONGOING", false, false, true, LEAD_ID);
		when(eventQuery.findEvent(CLUB_ID, EVENT_ID)).thenReturn(Optional.of(info));
		when(eventQuery.isOrganizer(CLUB_ID, EVENT_ID, LEAD_ID)).thenReturn(true);
		when(eventQuery.isEventLeadOrBoard(CLUB_ID, EVENT_ID, LEAD_ID)).thenReturn(true);
		UUID missingId = UUID.randomUUID();
		when(eventQuery.seatedMemberIds(EVENT_ID)).thenReturn(List.of(MEMBER_ID, missingId));

		LocalDate day1 = LocalDate.of(2026, 11, 10);
		EventAttendanceDay openDay = EventAttendanceDay.open(EVENT_ID, CLUB_ID, day1);
		ReflectionTestUtils.setField(openDay, "id", UUID.randomUUID());
		when(dayRepository.findByEventIdAndDayDate(EVENT_ID, day1)).thenReturn(Optional.of(openDay));
		when(dayRepository.findByEventIdAndDayDateForUpdate(EVENT_ID, day1)).thenReturn(Optional.of(openDay));
		when(dayRepository.saveAndFlush(any(EventAttendanceDay.class))).thenAnswer(inv -> inv.getArgument(0));

		AttendanceCodeResponse code = service.currentCode(CLUB_ID, EVENT_ID, LEAD_ID, "2026-11-10");
		assertThat(code.day()).isEqualTo("2026-11-10");
		assertThat(code.payload()).startsWith("clubee://attendance?type=EVENT&club=" + CLUB_ID + "&id=" + EVENT_ID + "&code=");
		String rawCode = code.payload().substring(code.payload().indexOf("&code=") + 6, code.payload().indexOf("&day="));

		when(recordRepository.findByEventIdAndDayDateAndAccountId(EVENT_ID, day1, MEMBER_ID))
			.thenReturn(Optional.empty());
		when(recordRepository.save(any(EventAttendanceRecord.class))).thenAnswer(inv -> {
			EventAttendanceRecord r = inv.getArgument(0);
			ReflectionTestUtils.setField(r, "id", UUID.randomUUID());
			return r;
		});

		AttendanceCheckInResponse checked = service.checkIn(
			CLUB_ID, EVENT_ID, MEMBER_ID, new AttendanceCheckInRequest(rawCode, "2026-11-10"));
		assertThat(checked.status()).isEqualTo("PRESENT");
		assertThat(checked.alreadyRecorded()).isFalse();

		UUID guestRegId = UUID.randomUUID();
		EventGuestSummary guest = new EventGuestSummary(
			guestRegId, "Khách Mời 1", "guest@example.com", "0912345678", "GP-ABC123", "CONFIRMED", true);
		when(eventQuery.findGuestRegistration(EVENT_ID, guestRegId)).thenReturn(Optional.of(guest));
		when(guestCheckInRepository.findByEventIdAndDayDateAndRegistrationId(EVENT_ID, day1, guestRegId))
			.thenReturn(Optional.empty());
		when(guestCheckInRepository.save(any(EventGuestCheckIn.class))).thenAnswer(inv -> inv.getArgument(0));

		GuestRegistrationRowResponse guestRow = service.checkInGuest(
			CLUB_ID, EVENT_ID, guestRegId, LEAD_ID, new GuestCheckInRequest("2026-11-10"));
		assertThat(guestRow.checkedIn()).isTrue();
		assertThat(guestRow.emailHint()).isEqualTo("g***@example.com");

		EventAttendanceRecord presentRec = EventAttendanceRecord.record(
			EVENT_ID, CLUB_ID, day1, MEMBER_ID, AttendanceStatus.PRESENT, AttendanceMethod.QR, false, MEMBER_ID, NOW);
		ReflectionTestUtils.setField(presentRec, "id", UUID.randomUUID());
		when(recordRepository.findByEventIdAndDayDate(EVENT_ID, day1)).thenReturn(List.of(presentRec));
		when(changeRepository.findByRecordIdInOrderByChangedAtDescIdDesc(any())).thenReturn(List.of());

		when(eventQuery.canExport(CLUB_ID, EVENT_ID, LEAD_ID)).thenReturn(true);
		AttendanceSheetResponse closed = service.closeAttendance(
			CLUB_ID, EVENT_ID, LEAD_ID, new CloseAttendanceRequest("CLOSE", 1L, "2026-11-10"));
		assertThat(closed.days()).containsExactly("2026-11-10", "2026-11-11");
		assertThat(closed.closedAt()).isEqualTo(NOW);
		assertThat(closed.allowedActions()).containsExactly("EDIT", "EXPORT");
		ActivityRef event = new ActivityRef(CLUB_ID, ContributionRefType.EVENT, EVENT_ID, "Festival 2 ngày");
		verify(ledger).recordAttendance(event, day1,
			Map.of(MEMBER_ID, AttendanceMark.PRESENT, missingId, AttendanceMark.ABSENT), NOW);

		when(recordRepository.findByEventIdAndDayDateAndAccountId(EVENT_ID, day1, MEMBER_ID))
			.thenReturn(Optional.of(presentRec));
		when(recordRepository.saveAndFlush(any(EventAttendanceRecord.class))).thenAnswer(inv -> inv.getArgument(0));
		Instant closedAt = NOW.minus(Duration.ofMinutes(30));
		ReflectionTestUtils.setField(openDay, "closedAt", closedAt);
		service.markOrEdit(CLUB_ID, EVENT_ID, MEMBER_ID, LEAD_ID,
			new MarkAttendanceRequest("LATE", 1L, "Vào sau khi khai mạc", "2026-11-10"));
		verify(edits).edited(info, day1, MEMBER_ID, new AttendanceEdits.Edit(presentRec.getId(),
			AttendanceStatus.PRESENT, AttendanceStatus.LATE, "Vào sau khi khai mạc", LEAD_ID));
		verifyNoMoreInteractions(edits);
		verify(ledger).recordAttendanceEdit(event, day1, MEMBER_ID, AttendanceMark.PRESENT, AttendanceMark.LATE,
			closedAt, NOW);

		assertThatThrownBy(() -> service.currentCode(CLUB_ID, EVENT_ID, LEAD_ID, "2026-11-10"))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException) ex).getErrorCode())
			.isEqualTo(ErrorCode.ATTENDANCE_CLOSED);
	}

	@Test
	void fullSheetIsNotCutIntoPages() {
		EventAttendanceInfo event = new EventAttendanceInfo(
			EVENT_ID, CLUB_ID, "CLB Guitar", "Đêm nhạc", START, START.plus(Duration.ofHours(3)),
			"Hội trường A", "ONGOING", false, false, true, LEAD_ID);
		when(eventQuery.seatedMemberIds(EVENT_ID))
			.thenReturn(Stream.generate(UUID::randomUUID).limit(230).toList());

		assertThat(service.fullSheet(event, LEAD_ID, null).rows().content()).hasSize(230);
	}

	@Test
	void exportIsOfferedToTheLeadAndBoardEvenAfterTheEventIsClosed() {
		EventAttendanceInfo event = new EventAttendanceInfo(
			EVENT_ID, CLUB_ID, "CLB Guitar", "Đêm nhạc", START, START.plus(Duration.ofHours(3)),
			"Hội trường A", "CLOSED", true, false, true, LEAD_ID);
		when(eventQuery.findEvent(CLUB_ID, EVENT_ID)).thenReturn(Optional.of(event));
		when(eventQuery.isOrganizer(CLUB_ID, EVENT_ID, LEAD_ID)).thenReturn(true);
		when(eventQuery.isOrganizer(CLUB_ID, EVENT_ID, MEMBER_ID)).thenReturn(true);
		when(eventQuery.canExport(CLUB_ID, EVENT_ID, LEAD_ID)).thenReturn(true);
		when(eventQuery.canExport(CLUB_ID, EVENT_ID, MEMBER_ID)).thenReturn(false);

		assertThat(service.getSheet(CLUB_ID, EVENT_ID, LEAD_ID, null, null, null, 0, 50).allowedActions())
			.containsExactly("EXPORT");
		assertThat(service.getSheet(CLUB_ID, EVENT_ID, MEMBER_ID, null, null, null, 0, 50).allowedActions())
			.isEmpty();
		assertThat(service.fullSheet(event, LEAD_ID, null).day()).isEqualTo("2026-11-10");
		assertThatThrownBy(() -> service.fullSheet(event, LEAD_ID, "2026-11-12"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(ex.getFieldErrorKeys()).containsOnlyKeys("day");
			});
	}

}
