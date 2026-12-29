package com.clubee.server.modules.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.attendance.dto.AttendanceCheckInRequest;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.dto.MarkAttendanceRequest;
import com.clubee.server.modules.attendance.service.SessionAttendanceService;
import com.clubee.server.modules.attendance.service.SessionQrService;
import com.clubee.server.modules.attendance.service.SessionRegistrationService;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.dto.EventTransitionRequest;
import com.clubee.server.modules.event.dto.GuestRegistrationRequest;
import com.clubee.server.modules.event.service.EventRegistrationService;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.event.service.GuestPassService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import({TestcontainersConfig.class, TestClubs.class})
class ConcurrentUseIT {

	private static final int PEOPLE = 50;

	private static final int SEATS = 10;

	@Autowired
	private TestClubs clubs;

	@Autowired
	private EventService events;

	@Autowired
	private EventRegistrationService registrations;

	@Autowired
	private GuestPassService guests;

	@Autowired
	private SessionService sessions;

	@Autowired
	private SessionRegistrationService sessionRegistrations;

	@Autowired
	private SessionQrService codes;

	@Autowired
	private SessionAttendanceService attendance;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID presidentId;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
	}

	@Test
	void fiftyPeopleCompetingForTenEventSeatsFillExactlyTen() throws Exception {
		UUID eventId = openEvent();
		List<UUID> members = members(PEOPLE);

		List<Object> outcomes = together(members.stream()
			.<Callable<Object>>map(memberId -> () -> registrations.register(clubId, eventId, memberId).status()).toList());

		assertThat(tally(outcomes)).isEqualTo(Map.of("CONFIRMED", 10L, "WAITLISTED", 40L));
		assertThat(jdbc.queryForObject("SELECT count(DISTINCT account_id) FROM event_registration WHERE event_id = ?",
			Integer.class, eventId)).isEqualTo(PEOPLE);

		List<UUID> seated = jdbc.queryForList(
			"SELECT account_id FROM event_registration WHERE event_id = ? AND status = 'CONFIRMED'", UUID.class, eventId);
		together(seated.stream().<Callable<Object>>map(memberId -> () -> registrations.cancel(clubId, eventId,
			registrationOf(eventId, memberId), memberId).status()).toList());
		assertThat(jdbc.queryForObject(
			"SELECT count(*) FROM event_registration WHERE event_id = ? AND status = 'CONFIRMED'", Integer.class, eventId))
			.isEqualTo(SEATS);
	}

	@Test
	void doubleClicksNeverCreateASecondRecord() throws Exception {
		UUID eventId = openEvent();
		UUID memberId = clubs.member(clubId, "Bấm Đúp");
		List<Object> registered = together(IntStream.range(0, 8)
			.<Callable<Object>>mapToObj(i -> () -> registrations.register(clubId, eventId, memberId).status()).toList());
		assertThat(tally(registered)).isEqualTo(Map.of("CONFIRMED", 1L, ErrorCode.ALREADY_REGISTERED.name(), 7L));

		GuestRegistrationRequest guest = new GuestRegistrationRequest("Khách Bấm Đúp", "khach.doi@example.com", null);
		List<Object> passes = together(IntStream.range(0, 8)
			.<Callable<Object>>mapToObj(i -> () -> guests.registerGuest(eventId, guest).status()).toList());
		assertThat(tally(passes)).isEqualTo(Map.of("CONFIRMED", 1L, ErrorCode.ALREADY_REGISTERED.name(), 7L));
	}

	@Test
	void sessionSeatsAndCheckInsStayConsistentUnderLoad() throws Exception {
		List<UUID> members = members(PEOPLE);
		Instant start = Instant.now().plus(Duration.ofMinutes(10));
		UUID limitedId = sessions.create(clubId, presidentId, new CreateSessionRequest("CLUB", null, "Buổi có chỗ", "",
			Instant.now().plus(Duration.ofDays(2)), Instant.now().plus(Duration.ofDays(2)).plus(Duration.ofHours(1)),
			"Phòng B2", SEATS, null)).id();
		assertThat(tally(together(members.stream().<Callable<Object>>map(memberId -> () -> sessionRegistrations
			.register(clubId, limitedId, memberId).myRegistration().status()).toList())))
			.isEqualTo(Map.of("CONFIRMED", 10L, "WAITLISTED", 40L));

		UUID openId = sessions.create(clubId, presidentId, new CreateSessionRequest("CLUB", null, "Sinh hoạt tuần", "",
			start, start.plus(Duration.ofHours(1)), "Phòng B2", null, null)).id();
		String payload = codes.currentCode(clubId, openId, presidentId).payload();
		String code = payload.substring(payload.indexOf("&code=") + 6);
		List<Callable<Object>> scans = new ArrayList<>();
		for (UUID memberId : members) {
			scans.add(() -> codes.checkIn(clubId, openId, memberId, new AttendanceCheckInRequest(code, null)).alreadyRecorded());
			scans.add(() -> codes.checkIn(clubId, openId, memberId, new AttendanceCheckInRequest(code, null)).alreadyRecorded());
		}
		assertThat(tally(together(scans))).isEqualTo(Map.of("false", 50L, "true", 50L));

		UUID lateId = clubs.member(clubId, "Ghi Tay");
		List<Object> marks = together(IntStream.range(0, 6).<Callable<Object>>mapToObj(i -> () -> attendance
			.markOrEdit(clubId, openId, lateId, presidentId, new MarkAttendanceRequest("PRESENT", 0L, null, null)).record()
			.status()).toList());
		assertThat(marks).filteredOn("PRESENT"::equals).hasSize(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM session_attendance_record WHERE session_id = ?",
			Integer.class, openId)).isEqualTo(PEOPLE + 1);
	}

	private UUID openEvent() {
		Instant start = Instant.now().plus(Duration.ofDays(5));
		UUID eventId = events.create(clubId, presidentId, new CreateEventRequest("Đêm nhạc", "", start,
			start.plus(Duration.ofHours(3)), "OFFLINE", "Hội trường", null, SEATS, null, true, false, presidentId)).id();
		events.transition(clubId, eventId, presidentId, new EventTransitionRequest("OPEN_REGISTRATION",
			events.get(clubId, eventId, presidentId).version(), null, null));
		return eventId;
	}

	private UUID registrationOf(UUID eventId, UUID memberId) {
		return jdbc.queryForObject(
			"SELECT id FROM event_registration WHERE event_id = ? AND account_id = ? AND status <> 'CANCELLED'", UUID.class,
			eventId, memberId);
	}

	private List<UUID> members(int count) {
		return IntStream.range(0, count).mapToObj(index -> clubs.member(clubId, "Thành viên " + index)).toList();
	}

	private static List<Object> together(List<Callable<Object>> actions) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService pool = Executors.newFixedThreadPool(actions.size())) {
			List<Future<Object>> futures = actions.stream().map(action -> pool.submit(() -> {
				start.await();
				try {
					return action.call();
				}
				catch (BusinessException ex) {
					return ex.getErrorCode().name();
				}
			})).toList();
			start.countDown();
			List<Object> outcomes = new ArrayList<>();
			for (Future<Object> future : futures) {
				outcomes.add(future.get());
			}
			return outcomes;
		}
	}

	private static Map<String, Long> tally(List<Object> outcomes) {
		return outcomes.stream().collect(Collectors.groupingBy(Object::toString, Collectors.counting()));
	}

}
