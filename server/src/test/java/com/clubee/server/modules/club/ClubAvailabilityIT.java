package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.attendance.dto.CreateSessionRequest;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.dto.ClubTransitionRequest;
import com.clubee.server.modules.club.service.ClubService;
import com.clubee.server.modules.event.dto.CreateEventRequest;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.finance.service.FundService;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.service.RecruitmentService;
import com.clubee.server.modules.task.dto.CreateTaskRequest;
import com.clubee.server.modules.task.service.TaskService;
import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import({TestcontainersConfig.class, TestClubs.class})
class ClubAvailabilityIT {

	@Autowired
	private TestClubs clubs;

	@Autowired
	private ClubService clubService;

	@Autowired
	private SessionService sessions;

	@Autowired
	private EventService events;

	@Autowired
	private RecruitmentService recruitments;

	@Autowired
	private FundService funds;

	@Autowired
	private EventSubcommitteeRepository subcommittees;

	@Autowired
	private EventStaffRepository staff;

	@Autowired
	private TaskService tasks;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	private UUID presidentId;

	private UUID clubId;

	@BeforeEach
	void setUp() {
		presidentId = clubs.account("Lê Chủ Nhiệm");
		clubId = clubs.club(presidentId);
	}

	@Test
	void suspendedClubStartsNoNewActivityUntilItReopens() {
		ClubDetailResponse suspended = transition("SUSPEND");

		assertThat(suspended.status()).isEqualTo("SUSPENDED");
		assertDenied(this::createSession, ErrorCode.CLUB_SUSPENDED);
		assertDenied(this::createEvent, ErrorCode.CLUB_SUSPENDED);
		assertDenied(() -> recruitments.create(clubId, presidentId,
			new RecruitmentRequest("Tuyển thành viên", "", null, null, null, null, null, null, null, null)),
			ErrorCode.CLUB_SUSPENDED);
		assertThat(sessions.scopes(clubId, presidentId)).isEmpty();

		assertThat(transition("REACTIVATE").status()).isEqualTo("ACTIVE");
		assertThat(createEvent()).isNotNull();
		createSession();
	}

	@Test
	void theClubProfileLeadsToItsGeneralFund() {
		ClubDetailResponse club = clubService.get(clubId, presidentId);

		assertThat(funds.get(clubId, UUID.fromString(club.generalFundId()), presidentId).kind()).hasToString("GENERAL");
	}

	@Test
	void collaboratorOpensTheClubAsAnEventGuestOnlyWhileOnTheTeam() {
		UUID collaboratorId = clubs.account("Bạn Cộng Tác");
		assertDenied(() -> clubService.get(clubId, collaboratorId), ErrorCode.NOT_A_MEMBER);
		UUID eventId = createEvent();
		EventSubcommittee logistics = subcommittees.saveAndFlush(
			EventSubcommittee.create(eventId, clubId, "Hậu cần", "", null));
		EventStaff joined = staff.saveAndFlush(EventStaff.join(eventId, logistics.getId(), collaboratorId,
			EventStaffKind.COLLABORATOR, false, Instant.now()));

		ClubDetailResponse seen = clubService.get(clubId, collaboratorId);

		assertThat(seen.viewerRole()).isEqualTo("EVENT_GUEST");
		assertThat(seen.allowedActions()).isEmpty();
		assertThat(seen.generalFundId()).isEmpty();
		assertThat(seen.memberCount()).isZero();
		assertThat(events.get(clubId, eventId, collaboratorId).name()).isEqualTo("Đêm nhạc");

		Instant now = Instant.now();
		UUID taskId = tasks.create(clubId, presidentId, new CreateTaskRequest("EVENT", eventId, "Thuê loa", "",
			presidentId, List.of(), now, now.plus(Duration.ofDays(2)), List.of(), "LOW")).id();
		assertThat(tasks.get(clubId, taskId, collaboratorId).title()).isEqualTo("Thuê loa");

		jdbc.update("UPDATE club_event SET status = 'CLOSED' WHERE id = ?", eventId);
		assertDenied(() -> events.get(clubId, eventId, collaboratorId), ErrorCode.EVENT_NOT_FOUND);
		assertDenied(() -> tasks.get(clubId, taskId, collaboratorId), ErrorCode.NOT_A_MEMBER);
		assertDenied(() -> clubService.get(clubId, collaboratorId), ErrorCode.NOT_A_MEMBER);
		jdbc.update("UPDATE club_event SET status = 'APPROVED' WHERE id = ?", eventId);
		assertThat(events.get(clubId, eventId, collaboratorId).name()).isEqualTo("Đêm nhạc");

		joined.leave(Instant.now());
		staff.saveAndFlush(joined);
		assertDenied(() -> clubService.get(clubId, collaboratorId), ErrorCode.NOT_A_MEMBER);
	}

	@Test
	void openingAClubCostsTheSameHoweverManyEventsItRuns() {
		UUID memberId = clubs.member(clubId, "Thành Viên Thường");
		createEvent();
		long before = queriesFor(memberId);
		for (int i = 0; i < 4; i++) {
			UUID eventId = createEvent();
			subcommittees.saveAndFlush(EventSubcommittee.create(eventId, clubId, "Hậu cần", "", null));
			subcommittees.saveAndFlush(EventSubcommittee.create(eventId, clubId, "Truyền thông", "", null));
		}

		assertThat(queriesFor(memberId)).isEqualTo(before).isLessThan(60);
	}

	private long queriesFor(UUID viewerId) {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		long before = statistics.getPrepareStatementCount();
		clubService.get(clubId, viewerId);
		long queries = statistics.getPrepareStatementCount() - before;
		statistics.setStatisticsEnabled(false);
		return queries;
	}

	private ClubDetailResponse transition(String action) {
		return clubService.transition(clubId, presidentId, new ClubTransitionRequest(action, "Nghỉ thi học kỳ",
			clubService.get(clubId, presidentId).version()));
	}

	private void createSession() {
		Instant start = Instant.now().plus(Duration.ofDays(2));
		sessions.create(clubId, presidentId, new CreateSessionRequest("CLUB", null, "Sinh hoạt tuần", "", start,
			start.plus(Duration.ofHours(1)), "Phòng B2", null, null));
	}

	private UUID createEvent() {
		Instant start = Instant.now().plus(Duration.ofDays(5));
		return UUID.fromString(events.create(clubId, presidentId, new CreateEventRequest("Đêm nhạc", "", start,
			start.plus(Duration.ofHours(3)), "OFFLINE", "Hội trường", null, null, null, false, false, presidentId)).id()
			.toString());
	}

	private static void assertDenied(ThrowingCallable call, ErrorCode code) {
		assertThatExceptionOfType(BusinessException.class).isThrownBy(call)
			.satisfies(ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
