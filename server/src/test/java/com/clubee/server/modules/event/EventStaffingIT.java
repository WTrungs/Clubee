package com.clubee.server.modules.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.dto.EventRegistrationRowResponse;
import com.clubee.server.modules.event.dto.EventTransitionRequest;
import com.clubee.server.modules.event.dto.InviteCandidateResponse;
import com.clubee.server.modules.event.dto.ScheduleConflictResponse;
import com.clubee.server.modules.event.dto.StaffCandidateResponse;
import com.clubee.server.modules.event.service.EventCandidateService;
import com.clubee.server.modules.event.service.EventRegistrationService;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.event.service.EventStaffSignupService;
import com.clubee.server.modules.event.service.EventSubcommitteeService;
import com.clubee.server.modules.member.api.MemberStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import({TestcontainersConfig.class, TestClubs.class})
class EventStaffingIT {

	private static final Instant START = Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(Duration.ofDays(6));

	private static final Instant END = START.plus(Duration.ofHours(3));

	@Autowired
	private TestClubs clubs;

	@Autowired
	private EventService events;

	@Autowired
	private EventCandidateService candidates;

	@Autowired
	private EventSubcommitteeService subcommittees;

	@Autowired
	private EventStaffSignupService signups;

	@Autowired
	private EventRegistrationService registrations;

	@Autowired
	private SessionService sessions;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID presidentId;

	private UUID clubId;

	private UUID memberId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
		memberId = clubs.member(clubId, "Nguyễn Văn An");
		clubs.moveTo(clubId, memberId, clubs.department(clubId, "Truyền thông"));
	}

	@Test
	void invitingWarnsAboutOverlappingActivitiesWithoutLeakingOtherClubs() {
		UUID otherPresidentId = clubs.account("Phạm Chủ Nhiệm");
		UUID otherClubId = clubs.club(otherPresidentId);
		clubs.join(otherClubId, memberId, MemberStatus.ACTIVE);
		UUID eventId = event(clubId, presidentId, "Đêm nhạc", START, END);
		session(clubId, presidentId, "Sinh hoạt tuần", START.minus(Duration.ofHours(1)), START.plus(Duration.ofHours(1)));
		session(clubId, presidentId, "Chạm mốc", START.minus(Duration.ofHours(2)), START);
		session(otherClubId, otherPresidentId, "Luyện nói", START.plus(Duration.ofHours(2)), END.plus(Duration.ofHours(1)));

		InviteCandidateResponse member = subcommittees.listStaffCandidates(clubId, eventId, presidentId, "an", null).stream()
			.filter(candidate -> candidate.id().equals(memberId))
			.findFirst()
			.orElseThrow();

		assertThat(member.departmentName()).isEqualTo("Truyền thông");
		assertThat(member.conflicts()).containsExactly(
			new ScheduleConflictResponse("SESSION", "Sinh hoạt tuần", START.minus(Duration.ofHours(1)),
				START.plus(Duration.ofHours(1))),
			new ScheduleConflictResponse("SESSION", null, START.plus(Duration.ofHours(2)), END.plus(Duration.ofHours(1))));
		assertThat(signups.getInfo(clubId, eventId, memberId).conflicts()).isEqualTo(member.conflicts());
	}

	@Test
	void anotherEventCountsOnlyForThePeopleTakingPart() {
		UUID eventId = event(clubId, presidentId, "Đêm nhạc", START, END);
		UUID workshopId = event(clubId, presidentId, "Workshop", START, END);
		events.transition(clubId, workshopId, presidentId, new EventTransitionRequest("OPEN_REGISTRATION",
			events.get(clubId, workshopId, presidentId).version(), null, null));
		UUID idleId = clubs.member(clubId, "Trần Rảnh");
		registrations.register(clubId, workshopId, memberId);

		List<InviteCandidateResponse> people = subcommittees.listStaffCandidates(clubId, eventId, presidentId, null, null);

		assertThat(people).filteredOn(person -> !person.conflicts().isEmpty()).extracting(InviteCandidateResponse::id)
			.containsExactlyInAnyOrder(presidentId, memberId).doesNotContain(idleId);
		assertThat(candidates.listLeadCandidates(clubId, presidentId, "an")).filteredOn(p -> p.id().equals(memberId))
			.extracting(StaffCandidateResponse::departmentName).containsExactly("Truyền thông");
	}

	@Test
	void overlappingEventWithGuestsOrWithoutALeadDoesNotBreakSignup() {
		UUID eventId = event(clubId, presidentId, "Đêm nhạc", START, END);
		UUID openDayId = event(clubId, presidentId, "Ngày hội", START, END);
		jdbc.update("UPDATE club_event SET lead_account_id = NULL WHERE id = ?", openDayId);
		jdbc.update("""
			INSERT INTO event_registration (id, event_id, club_id, guest_full_name, guest_email, guest_code, status,
				registered_at, created_at, updated_at, version)
			VALUES (?, ?, ?, 'Khách Mời', 'khach@example.com', ?, 'CONFIRMED', now(), now(), now(), 0)
			""", UUID.randomUUID(), openDayId, clubId, UUID.randomUUID().toString());

		assertThat(signups.getInfo(clubId, eventId, memberId).conflicts()).isEmpty();
	}

	@Test
	void studentIdsShowOnlyWhenTheClubCollectsThem() {
		String studentId = "SV" + UUID.randomUUID().toString().substring(0, 8);
		jdbc.update("UPDATE account SET student_id = ?, faculty_id = ?, class_name = ? WHERE id = ?", studentId,
			StudentFixtures.FACULTY_ID, StudentFixtures.CLASS_NAME, memberId);
		UUID eventId = event(clubId, presidentId, "Workshop", START, END);
		events.transition(clubId, eventId, presidentId, new EventTransitionRequest("OPEN_REGISTRATION",
			events.get(clubId, eventId, presidentId).version(), null, null));
		registrations.register(clubId, eventId, memberId);

		assertThat(studentIdsOf(eventId)).containsOnlyNulls();

		jdbc.update("UPDATE club SET collects_student_id = TRUE WHERE id = ?", clubId);
		assertThat(studentIdsOf(eventId)).containsExactly(studentId);
	}

	private List<String> studentIdsOf(UUID eventId) {
		return registrations.list(clubId, eventId, presidentId, null, null, 0, 20).content().stream()
			.map(EventRegistrationRowResponse::studentId)
			.toList();
	}

	private UUID event(UUID ownerClubId, UUID actorId, String name, Instant startAt, Instant endAt) {
		return events.create(ownerClubId, actorId, new CreateEventRequest(name, "", startAt, endAt, "OFFLINE",
			"Hội trường", null, null, null, false, false, actorId)).id();
	}

	private void session(UUID ownerClubId, UUID actorId, String title, Instant startAt, Instant endAt) {
		sessions.create(ownerClubId, actorId, new CreateSessionRequest("CLUB", null, title, "", startAt, endAt,
			"Phòng B2", null, null));
	}

}
