package com.clubee.server.modules.statistics;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestClubs;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.asset.service.AssetLoanService;
import com.clubee.server.modules.attendance.dto.SessionSummaryResponse;
import com.clubee.server.modules.attendance.entity.AbsenceRequest;
import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionScopeType;
import com.clubee.server.modules.attendance.repository.AbsenceRequestRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.attendance.service.SessionService;
import com.clubee.server.modules.event.dto.EventSummaryResponse;
import com.clubee.server.modules.event.dto.SharedEventResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.service.EventCoHostService;
import com.clubee.server.modules.event.service.EventService;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.finance.dto.FundSummaryResponse;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.finance.service.FundService;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.recruitment.dto.RecruitmentRequest;
import com.clubee.server.modules.recruitment.dto.RecruitmentSummary;
import com.clubee.server.modules.recruitment.service.RecruitmentService;
import com.clubee.server.modules.roster.dto.BacklogFilter;
import com.clubee.server.modules.roster.dto.BacklogItemResponse;
import com.clubee.server.modules.roster.dto.JoinRequestResponse;
import com.clubee.server.modules.roster.dto.LeaveRequestResponse;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import com.clubee.server.modules.roster.service.BacklogQueryService;
import com.clubee.server.modules.roster.service.JoinRequestService;
import com.clubee.server.modules.roster.service.LeaveDecisionService;
import com.clubee.server.modules.statistics.dto.NavCountsResponse;
import com.clubee.server.modules.statistics.dto.NavCountsResponse.ClubTotal;
import com.clubee.server.modules.statistics.service.NavCountService;
import com.clubee.server.modules.task.dto.TaskSummaryResponse;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import com.clubee.server.modules.task.service.TaskService;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.dto.CreateTermRequest;
import com.clubee.server.modules.term.dto.SaveAppointmentsRequest;
import com.clubee.server.modules.term.dto.StartHandoverRequest;
import com.clubee.server.modules.term.service.HandoverReadService;
import com.clubee.server.modules.term.service.HandoverService;
import com.clubee.server.modules.term.service.TermPreparationService;
import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class, TestClubs.class})
class NavCountIT {

	private static final int QUERY_CEILING = 30;

	@Autowired private NavCountService navCounts;
	@Autowired private TestClubs clubs;
	@Autowired private ClubAccess clubAccess;
	@Autowired private MembershipRepository memberships;
	@Autowired private LeaveRequestRepository leaveRequests;
	@Autowired private BacklogItemRepository backlogItems;
	@Autowired private EventRepository events;
	@Autowired private EventCoHostRepository coHosts;
	@Autowired private EventSubcommitteeRepository subcommittees;
	@Autowired private EventStaffRepository eventStaff;
	@Autowired private SessionRepository sessions;
	@Autowired private AbsenceRequestRepository absences;
	@Autowired private TaskRepository tasks;
	@Autowired private AssetRepository assets;
	@Autowired private AssetLoanRepository loans;
	@Autowired private FundRepository funds;
	@Autowired private FinanceTransactionRepository transactions;
	@Autowired private AdvanceRepository advances;
	@Autowired private OrgProvisioning org;
	@Autowired private TermApi terms;
	@Autowired private JoinRequestService joinRequestService;
	@Autowired private LeaveDecisionService leaveDecisionService;
	@Autowired private BacklogQueryService backlogService;
	@Autowired private EventService eventService;
	@Autowired private EventCoHostService coHostService;
	@Autowired private SessionService sessionService;
	@Autowired private TaskService taskService;
	@Autowired private AssetLoanService loanService;
	@Autowired private FundService fundService;
	@Autowired private RecruitmentService recruitmentService;
	@Autowired private TermPreparationService termPreparation;
	@Autowired private HandoverService handoverService;
	@Autowired private HandoverReadService handoverReader;
	@Autowired private EntityManagerFactory entityManagerFactory;
	@Autowired private JdbcTemplate jdbc;

	private Instant now;

	private LocalDate today;

	private UUID hostClubId;

	private UUID hostPresidentId;

	@BeforeEach
	void setUp() {
		now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		today = clubs.today();
		hostPresidentId = clubs.account("Chủ nhiệm CLB bạn");
		hostClubId = clubs.club(hostPresidentId);
	}

	@Test
	void everyNumberMatchesTheFlagsOfItsList() {
		Busy club = busyClub(clubs.account("Lê Chủ Nhiệm"));

		assertThat(countsOf(club.presidentId(), club).items())
			.isEqualTo(new NavCountsResponse.Items(6, 2, 2, 2, 2, 5, 2, 0, 1));
		assertThat(countsOf(club.presidentId(), club).detail())
			.isEqualTo(new NavCountsResponse.Detail(2, 1, 3, 1, 1, 2, 4, 1));
		assertThat(countsOf(club.treasurerId(), club).items())
			.isEqualTo(new NavCountsResponse.Items(6, 2, 2, 0, 2, 7, 2, 0, 0));
		assertThat(countsOf(club.treasurerId(), club).detail())
			.isEqualTo(new NavCountsResponse.Detail(2, 1, 3, 1, 1, 2, 6, 1));

		for (UUID viewerId : List.of(club.presidentId(), club.treasurerId())) {
			NavCountsResponse counts = countsOf(viewerId, club);
			NavCountsResponse.Detail detail = counts.detail();
			String clubId = club.id().toString();
			assertThat(joinRequestService.list(clubId, viewerId, 0, 50).content().stream()
				.filter(JoinRequestResponse::actionRequired)).hasSize(detail.joinRequests());
			assertThat(leaveDecisionService.list(clubId, viewerId, null, 0, 50).content().stream()
				.filter(LeaveRequestResponse::actionRequired)).hasSize(detail.leaveRequests());
			assertThat(backlogService.list(clubId, viewerId, new BacklogFilter(null, null, null), 0, 50).content()
				.stream().filter(BacklogItemResponse::actionRequired)).hasSize(detail.backlog());
			assertThat(eventService.list(club.id(), viewerId, null, null, null, 0, 50).content().stream()
				.filter(EventSummaryResponse::actionRequired)).hasSize(detail.eventApprovals());
			assertThat(coHostService.listInvitations(club.id(), viewerId).stream()
				.filter(SharedEventResponse::actionRequired)).hasSize(detail.coHostInvites());
			assertThat(loanService.list(club.id(), viewerId, false, null, false, null, null, 0, 50).content().stream()
				.filter(AssetLoanResponse::actionRequired)).hasSize(detail.loans());
			assertThat(fundActions(club, viewerId, FundKind.GENERAL)).isEqualTo(detail.generalFund());
			assertThat(fundActions(club, viewerId, FundKind.EVENT)).isEqualTo(detail.eventFunds());
			assertThat(recruitmentService.list(club.id(), viewerId, 0, 50).content().stream()
				.mapToLong(RecruitmentSummary::actionCount).sum()).isEqualTo(counts.items().recruitments());
			assertListedTasksAndSessionsMatch(club, viewerId, counts);
		}
		assertListedTasksAndSessionsMatch(club, club.memberId(), countsOf(club.memberId(), club));
	}

	@Test
	void peopleWithoutPermissionOnlySeeTheirOwnWork() {
		Busy club = busyClub(clubs.account("Lê Chủ Nhiệm"));
		UUID bystanderId = clubs.member(club.id(), "Người ngoài cuộc");
		jdbc.update("UPDATE membership SET status = 'ON_LEAVE' WHERE club_id = ? AND account_id = ?", club.id(),
			club.treasurerId());

		assertThat(countsOf(club.memberId(), club).items())
			.isEqualTo(new NavCountsResponse.Items(0, 0, 1, 1, 0, 0, 0, 0, 1));
		for (UUID viewerId : List.of(bystanderId, club.treasurerId())) {
			NavCountsResponse counts = countsOf(viewerId, club);
			assertThat(counts.items()).isEqualTo(NOTHING);
			assertThat(counts.detail()).isEqualTo(NO_DETAIL);
			assertThat(counts.clubs()).isEmpty();
		}
	}

	@Test
	void moneyTheViewerCannotOpenIsNotCounted() {
		Busy club = busyClub(clubs.account("Lê Chủ Nhiệm"));
		UUID approverId = clubs.member(club.id(), "Chỉ có quyền duyệt tạm ứng");
		clubs.holdsCustomRole(club.id(), approverId, Permission.FIN_08);
		UUID viewingApproverId = clubs.member(club.id(), "Duyệt và xem tài chính");
		clubs.holdsCustomRole(club.id(), viewingApproverId, Permission.FIN_08, Permission.FIN_15);

		assertThat(countsOf(approverId, club).items().finance()).isZero();
		assertThat(fundActions(club, approverId, FundKind.GENERAL)).isZero();
		assertThat(countsOf(viewingApproverId, club).detail().generalFund()).isEqualTo(2)
			.isEqualTo(fundActions(club, viewingApproverId, FundKind.GENERAL));
	}

	@Test
	void personInSeveralClubsSeesTheTotalOfEachAndTheItemsOfTheChosenOne() {
		UUID personId = clubs.account("Người nhiều CLB");
		Busy first = busyClub(personId);
		Busy second = busyClub(personId);
		UUID quietClubId = clubs.club(clubs.account("Chủ nhiệm khác"));
		clubs.join(quietClubId, personId, MemberStatus.ACTIVE);

		NavCountsResponse withoutClub = navCounts.countsOf(personId, null);
		assertThat(withoutClub.items()).isEqualTo(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 2));
		assertThat(withoutClub.detail()).isEqualTo(NO_DETAIL);
		assertThat(withoutClub.clubs()).containsExactlyInAnyOrder(new ClubTotal(first.id(), 21),
			new ClubTotal(second.id(), 21));

		NavCountsResponse chosen = navCounts.countsOf(personId, second.id().toString());
		assertThat(chosen.items()).isEqualTo(new NavCountsResponse.Items(6, 2, 2, 2, 2, 5, 2, 0, 2));
		assertThat(chosen.clubs()).isEqualTo(withoutClub.clubs());

		for (String unusable : List.of("", "khong-phai-ma", quietClubId.toString(), hostClubId.toString(),
			UUID.randomUUID().toString())) {
			assertThat(navCounts.countsOf(personId, unusable)).as(unusable).isEqualTo(withoutClub);
		}
	}

	@Test
	void standingsGrantExactlyWhatEachClubGrants() {
		UUID personId = clubs.account("Người nhiều vai");
		UUID ownClubId = clubs.club(personId);
		UUID otherClubId = clubs.club(clubs.account("Chủ nhiệm khác"));
		clubs.join(otherClubId, personId, MemberStatus.ACTIVE);
		clubs.holdsClubPosition(otherClubId, personId, PositionRole.TREASURER);
		UUID plainClubId = clubs.club(clubs.account("Chủ nhiệm khác nữa"));
		clubs.join(plainClubId, personId, MemberStatus.PROBATION);
		UUID customClubId = clubs.club(clubs.account("Chủ nhiệm có role riêng"));
		clubs.join(customClubId, personId, MemberStatus.ACTIVE);
		clubs.holdsCustomRole(customClubId, personId, Permission.FIN_08, Permission.MEM_03);
		UUID endedClubId = clubs.club(clubs.account("Chủ nhiệm hết nhiệm kỳ"));
		clubs.join(endedClubId, personId, MemberStatus.ACTIVE);
		clubs.holdsClubPosition(endedClubId, personId, PositionRole.TREASURER);
		jdbc.update("UPDATE term SET status = 'CLOSED' WHERE club_id = ?", endedClubId);
		UUID revokedClubId = clubs.club(clubs.account("Chủ nhiệm đã thu hồi chức"));
		clubs.join(revokedClubId, personId, MemberStatus.ACTIVE);
		UUID revokedId = clubs.holdsClubPosition(revokedClubId, personId, PositionRole.TREASURER);
		jdbc.update("UPDATE position_assignment SET start_on = start_on - 3, end_on = start_on - 1, revoked_at = now(),"
			+ " revoked_on = start_on - 1 WHERE id = ?", revokedId);
		UUID leftClubId = clubs.club(clubs.account("Chủ nhiệm cũ"));
		clubs.join(leftClubId, personId, MemberStatus.ACTIVE);
		clubs.leave(leftClubId, personId);

		List<ClubStanding> standings = clubAccess.standingsOf(personId);

		assertThat(standings).extracting(ClubStanding::clubId)
			.containsExactlyInAnyOrder(ownClubId, otherClubId,
			plainClubId, customClubId, endedClubId, revokedClubId);
		assertThat(standings).allSatisfy(standing -> assertThat(standing.permissions())
			.isEqualTo(clubAccess.permissionsAt(standing.clubId(), personId, AccessScope.club())));
		assertThat(standings).filteredOn(standing -> standing.permissions().isEmpty())
			.extracting(ClubStanding::clubId).containsExactlyInAnyOrder(plainClubId, endedClubId, revokedClubId);
		assertThat(standings).filteredOn(standing -> standing.clubId().equals(customClubId)).singleElement()
			.satisfies(standing -> assertThat(standing.permissions())
				.containsExactlyInAnyOrder(Permission.FIN_08, Permission.MEM_03));
	}

	@Test
	void dissolvedClubCountsNothing() {
		UUID personId = clubs.account("Lê Chủ Nhiệm");
		Busy club = busyClub(personId);
		clubs.dissolve(club.id());

		NavCountsResponse counts = countsOf(personId, club);

		assertThat(counts.items()).isEqualTo(NOTHING);
		assertThat(counts.detail()).isEqualTo(NO_DETAIL);
		assertThat(counts.clubs()).isEmpty();
	}

	@Test
	void collaboratorsAndLockedEventsFollowMyTaskList() {
		UUID helperId = clubs.account("Cộng tác viên");
		Event open = event(hostClubId, hostPresidentId, EventStatus.APPROVED);
		EventStaff place = staff(open, helperId);
		task(hostClubId, open, "Việc của CTV", helperId, hostPresidentId);
		Event other = event(hostClubId, hostPresidentId, EventStatus.APPROVED);
		task(hostClubId, other, "Sự kiện không tham gia", helperId, hostPresidentId);
		Event closed = event(hostClubId, hostPresidentId, EventStatus.CLOSED);
		staff(closed, helperId);
		task(hostClubId, closed, "Sự kiện đã đóng", helperId, hostPresidentId);

		NavCountsResponse counts = navCounts.countsOf(helperId, hostClubId.toString());
		assertThat(counts.items()).isEqualTo(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 1));
		assertThat(counts.clubs()).isEmpty();
		assertThat(flaggedOwnTasks(helperId)).containsExactly("Việc của CTV");

		place.leave(now);
		eventStaff.saveAndFlush(place);
		assertThat(navCounts.countsOf(helperId, null).items()).isEqualTo(NOTHING);
		assertThat(flaggedOwnTasks(helperId)).isEmpty();
	}

	@Test
	void handledWorkDisappearsFromTheCounts() {
		Busy club = busyClub(clubs.account("Lê Chủ Nhiệm"));
		jdbc.update("UPDATE leave_request SET status = 'REJECTED', decided_by = ?, decided_at = now(),"
			+ " decision_note = 'Chưa phù hợp' WHERE club_id = ?", club.presidentId(), club.id());
		Task started = tasks.findByOwnerId(club.presidentId()).stream()
			.filter(task -> task.getTitle().equals("Mới giao")).findFirst().orElseThrow();
		started.start();
		tasks.save(started);
		transactions.findByClubIdInAndStatusIn(List.of(club.id()),
			TransactionStatus.PENDING).stream()
			.filter(transaction -> transaction.getProposerId().equals(club.treasurerId()))
			.forEach(transaction -> {
				transaction.approve(club.presidentId(), now);
				transactions.saveAndFlush(transaction);
			});

		assertThat(countsOf(club.presidentId(), club).items())
			.isEqualTo(new NavCountsResponse.Items(5, 2, 2, 1, 2, 4, 2, 0, 0));
		assertThat(countsOf(club.treasurerId(), club).items().finance()).isEqualTo(8);
	}

	@Test
	void incomingBoardSeesHandoverItemsWaitingForThem() {
		UUID presidentId = clubs.account("Chủ nhiệm cũ");
		UUID clubId = clubs.club(presidentId);
		UUID incomingId = clubs.member(clubId, "Chủ nhiệm mới");
		generalFund(clubId);
		speaker(clubId, presidentId);
		UUID fromTermId = terms.findCurrent(clubId).orElseThrow().id();
		termPreparation.create(clubId, presidentId, new CreateTermRequest("Nhiệm kỳ kế tiếp",
			today.plusYears(1).toString(), today.plusYears(2).toString()));
		UUID toTermId = terms.listByClub(clubId).stream().filter(term -> !term.id().equals(fromTermId)).findFirst()
			.orElseThrow().id();
		var handover = handoverService.start(clubId, presidentId, new StartHandoverRequest(fromTermId, toTermId));
		handoverService.save(clubId, handover.id(), presidentId, new SaveAppointmentsRequest(
			List.of(new SaveAppointmentsRequest.Row("PRESIDENT", null, incomingId)), handover.version()));
		int waiting = (int) handoverReader.detail(clubId, handover.id(), incomingId).actionCounts().get("total");

		assertThat(waiting).isPositive();
		NavCountsResponse counts = navCounts.countsOf(incomingId, clubId.toString());
		assertThat(counts.items()).isEqualTo(new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, waiting, 0));
		assertThat(counts.clubs()).containsExactly(new ClubTotal(clubId, waiting));
		assertThat(navCounts.countsOf(presidentId, clubId.toString()).items().terms()).isZero();

		jdbc.update("UPDATE membership SET status = 'ON_LEAVE' WHERE club_id = ? AND account_id = ?", clubId,
			incomingId);
		assertThat(navCounts.countsOf(incomingId, clubId.toString()).items().terms()).isZero();
	}

	@Test
	void numberOfQueriesDoesNotGrowWithClubsOrRows() {
		UUID oneClubPerson = clubs.account("Một CLB");
		Busy only = busyClub(oneClubPerson);
		UUID threeClubPerson = clubs.account("Ba CLB");
		Busy first = busyClub(threeClubPerson);
		busyClub(threeClubPerson);
		busyClub(threeClubPerson);
		for (int index = 0; index < 5; index++) {
			moreRows(first);
		}

		long single = queriesOf(oneClubPerson, only);
		long several = queriesOf(threeClubPerson, first);

		assertThat(several).isEqualTo(single);
		assertThat(single).isLessThanOrEqualTo(QUERY_CEILING);
	}

	private long queriesOf(UUID accountId, Busy club) {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		assertThat(countsOf(accountId, club).clubs()).isNotEmpty();
		return statistics.getPrepareStatementCount();
	}

	private void assertListedTasksAndSessionsMatch(Busy club, UUID viewerId, NavCountsResponse counts) {
		assertThat(taskService.listClubTasks(club.id(), viewerId, null, null, null, null, null, null, null, 0, 50).content()
			.stream().filter(TaskSummaryResponse::actionRequired)).hasSize(counts.items().tasks());
		assertThat(flaggedOwnTasks(viewerId)).hasSize(counts.items().myTasks());
		assertThat(sessionService.list(club.id(), viewerId, "UPCOMING", null, null, null, 0, 50).content().stream()
			.mapToInt(SessionSummaryResponse::actionCount).sum()).isEqualTo(counts.items().sessions());
	}

	private List<String> flaggedOwnTasks(UUID viewerId) {
		return taskService.listMyTasks(viewerId, null, null, null, null, null, null, 0, 50).content().stream()
			.filter(TaskSummaryResponse::actionRequired)
			.map(TaskSummaryResponse::title)
			.toList();
	}

	private int fundActions(Busy club, UUID viewerId, FundKind kind) {
		return fundService.list(club.id(), viewerId, kind.name(), null, 0, 50).content().stream()
			.mapToInt(FundSummaryResponse::actionCount)
			.sum();
	}

	private NavCountsResponse countsOf(UUID accountId, Busy club) {
		return navCounts.countsOf(accountId, club.id().toString());
	}

	private Busy busyClub(UUID presidentId) {
		UUID clubId = clubs.club(presidentId);
		UUID treasurerId = clubs.member(clubId, "Trần Thủ Quỹ");
		clubs.holdsClubPosition(clubId, treasurerId, PositionRole.TREASURER);
		UUID memberId = clubs.member(clubId, "Nguyễn An");
		Busy club = new Busy(clubId, presidentId, treasurerId, memberId);
		joinRequest(club);
		joinRequest(club);
		leaveRequest(club, clubs.member(clubId, "Người xin nghỉ"));
		leaveBacklog(club);
		event(clubId, memberId, EventStatus.PENDING_APPROVAL);
		event(clubId, memberId, EventStatus.DRAFT);
		coHostInvite(club, EventStatus.APPROVED);
		coHostInvite(club, EventStatus.CANCELLED);
		sessionsWithAbsences(club);
		ownTasks(club);
		assetLoans(club);
		money(club);
		applications(club);
		return club;
	}

	private void moreRows(Busy club) {
		joinRequest(club);
		event(club.id(), club.memberId(), EventStatus.PENDING_APPROVAL);
		coHostInvite(club, EventStatus.APPROVED);
		task(club.id(), null, "Thêm việc", club.presidentId(), club.memberId());
		transactions.saveAndFlush(FinanceTransaction.expenseProposal(generalFund(club.id()), 10_000,
			FinanceCategory.EQUIPMENT, "Mua dây đàn", club.memberId(), today, now));
	}

	private void joinRequest(Busy club) {
		memberships.saveAndFlush(Membership.request(club.id(), clubs.account("Người xin vào"), "Em thích âm nhạc",
			null, now));
	}

	private void leaveRequest(Busy club, UUID accountId) {
		UUID membershipId = memberships
			.findByClubIdAndAccountIdAndStatusNot(club.id(), accountId, MemberStatus.LEFT).orElseThrow().getId();
		leaveRequests.saveAndFlush(LeaveRequest.of(club.id(), membershipId, accountId, "Bận ôn thi"));
	}

	private void leaveBacklog(Busy club) {
		UUID formerId = clubs.account("Người đã rời");
		UUID membershipId = clubs.join(club.id(), formerId, MemberStatus.ACTIVE).getId();
		Task open = task(club.id(), null, "Việc bỏ lại", formerId, club.memberId());
		Task finished = task(club.id(), null, "Việc đã xong", formerId, club.memberId());
		finished.approve("");
		tasks.save(finished);
		UUID positionId = clubs.holdsClubPosition(club.id(), formerId, PositionRole.VICE_PRESIDENT);
		AssetLoan borrowed = loan(club, formerId);
		borrowed.approve(club.presidentId(), now);
		loans.saveAndFlush(borrowed);
		clubs.leave(club.id(), formerId);
		Map.of(open.getId(), BacklogKind.TASK, finished.getId(), BacklogKind.TASK, positionId, BacklogKind.POSITION,
			borrowed.getId(), BacklogKind.ASSET_LOAN).forEach((refId, kind) -> backlogItems.saveAndFlush(
				BacklogItem.of(club.id(), membershipId, formerId, kind, refId)));
	}

	private Event event(UUID clubId, UUID proposerId, EventStatus status) {
		Instant startAt = now.plus(Duration.ofDays(7));
		return events.saveAndFlush(Event.create(clubId, "CLB", "Đêm nhạc", "", startAt, startAt.plusSeconds(7200),
			EventFormat.OFFLINE, "Hội trường", null, 50, null, false, false, status, proposerId, null, proposerId));
	}

	private EventStaff staff(Event event, UUID accountId) {
		EventSubcommittee sub = subcommittees.saveAndFlush(EventSubcommittee.create(event.getId(), event.getClubId(),
			"Hậu cần", "", null));
		return eventStaff.saveAndFlush(EventStaff.join(event.getId(), sub.getId(), accountId,
			EventStaffKind.COLLABORATOR, false, now));
	}

	private void coHostInvite(Busy club, EventStatus eventStatus) {
		Event shared = event(hostClubId, hostPresidentId, eventStatus);
		coHosts.saveAndFlush(EventCoHost.invite(shared.getId(), hostClubId, club.id(), "CLB được mời", "Mời bạn",
			hostPresidentId, now));
	}

	private void sessionsWithAbsences(Busy club) {
		Session byMember = session(club, club.memberId());
		Session byPresident = session(club, club.presidentId());
		Session cancelled = session(club, club.memberId());
		cancelled.cancel(club.presidentId(), now, "Hết phòng");
		sessions.save(cancelled);
		Session closed = session(club, club.memberId());
		closed.closeAttendance(club.presidentId(), now);
		sessions.save(closed);
		for (Session session : List.of(byMember, byPresident, cancelled, closed)) {
			absences.save(AbsenceRequest.submit(session.getId(), club.id(), clubs.account("Người xin vắng"),
				"Trùng lịch thi"));
		}
	}

	private Session session(Busy club, UUID creatorId) {
		Instant startAt = now.plus(Duration.ofDays(2));
		return sessions.save(Session.create(club.id(), SessionScopeType.CLUB, null, null, "Sinh hoạt", "", startAt,
			startAt.plusSeconds(7200), "Phòng A203", null, null, creatorId));
	}

	private void ownTasks(Busy club) {
		task(club.id(), null, "Mới giao", club.presidentId(), club.memberId());
		Task running = task(club.id(), null, "Đang làm", club.presidentId(), club.memberId());
		running.start();
		tasks.save(running);
		Task submitted = task(club.id(), null, "Chờ nghiệm thu", clubs.member(club.id(), "Người nộp"),
			club.presidentId());
		submitted.start();
		submitted.submit("Đã xong", now);
		tasks.save(submitted);
		Event closed = event(club.id(), club.memberId(), EventStatus.CLOSED);
		task(club.id(), closed, "Việc của sự kiện đã đóng", club.presidentId(), club.memberId());
		task(club.id(), null, "Việc của thành viên", club.memberId(), club.presidentId());
	}

	private Task task(UUID clubId, Event event, String title, UUID ownerId, UUID assignerId) {
		return tasks.save(Task.create(clubId, "CLB", event == null ? TaskScopeType.CLUB : TaskScopeType.EVENT,
			event == null ? null : event.getId(), title, "", assignerId, ownerId, now, now.plus(Duration.ofDays(3)),
			TaskPriority.MEDIUM));
	}

	private void assetLoans(Busy club) {
		loans.saveAndFlush(loan(club, club.memberId()));
		loans.saveAndFlush(loan(club, club.memberId()));
		AssetLoan rejected = loan(club, club.memberId());
		rejected.reject(club.presidentId(), now, "Hết loa");
		loans.saveAndFlush(rejected);
	}

	private AssetLoan loan(Busy club, UUID borrowerId) {
		return AssetLoan.request(club.id(), speaker(club.id(), club.presidentId()).getId(), "Loa kéo", borrowerId,
			"Nguyễn An", 1, "Tập nhạc", today, today.plusDays(2), now);
	}

	private Asset speaker(UUID clubId, UUID creatorId) {
		return assets.save(Asset.create(clubId, "Loa kéo", AssetCategory.AUDIO_LIGHTING, null, "Kho", null, "", 5, 0,
			0, 0, creatorId));
	}

	private void money(Busy club) {
		Fund general = generalFund(club.id());
		Fund eventFund = funds.saveAndFlush(Fund.event(club.id(),
			event(club.id(), club.memberId(), EventStatus.APPROVED).getId()));
		transactions.saveAndFlush(proposal(general, club.memberId()));
		transactions.saveAndFlush(proposal(general, club.treasurerId()));
		transactions.saveAndFlush(proposal(general, club.presidentId()));
		transactions.saveAndFlush(proposal(eventFund, club.memberId()));
		FinanceTransaction approved = proposal(general, club.memberId());
		approved.approve(club.presidentId(), now);
		transactions.saveAndFlush(approved);
		advances.saveAndFlush(advance(general, club.memberId()));
		Advance waiting = advance(general, club.treasurerId());
		advances.saveAndFlush(waiting);
		Advance agreed = advance(general, club.memberId());
		agreed.approve(club.presidentId(), now);
		advances.saveAndFlush(agreed);
		Advance held = advance(general, club.memberId());
		held.approve(club.presidentId(), now);
		held.disburse(club.treasurerId(), today, transactions.saveAndFlush(FinanceTransaction.income(general, 50_000,
			FinanceCategory.SPONSORSHIP, "Tài trợ", today, club.treasurerId(), now)).getId());
		held.lineSubmitted();
		advances.saveAndFlush(held);
	}

	private Fund generalFund(UUID clubId) {
		return funds.findByClubIdAndKind(clubId, FundKind.GENERAL)
			.orElseGet(() -> funds.saveAndFlush(Fund.general(clubId)));
	}

	private FinanceTransaction proposal(Fund fund, UUID proposerId) {
		return FinanceTransaction.expenseProposal(fund, 100_000, FinanceCategory.EQUIPMENT, "Mua dây đàn",
			proposerId, today, now);
	}

	private Advance advance(Fund fund, UUID requesterId) {
		return Advance.propose(fund, requesterId, 50_000, "Mua nước uống", FinanceCategory.FOOD, today.plusDays(7));
	}

	private void applications(Busy club) {
		UUID departmentId = org.createDepartmentIfMissing(club.id(), terms.findCurrent(club.id()).orElseThrow().id(),
			"Ban chuyên môn", "", null, null);
		Instant opensAt = now.plus(Duration.ofDays(1));
		UUID recruitmentId = recruitmentService.create(club.id(), club.presidentId(), new RecruitmentRequest(
			"Đợt tuyển mẫu", "Mô tả", opensAt, opensAt.plus(Duration.ofDays(5)),
			List.of(new RecruitmentRequest.Quota(departmentId, 5)),
			List.of(new RecruitmentRequest.Round(null, "Lọc đơn")), List.of(), List.of(), List.of(), null)).id();
		jdbc.update("UPDATE recruitment SET opens_at = now() - interval '1 day' WHERE id = ?", recruitmentId);
		for (Map.Entry<String, Integer> entry : Map.of("SUBMITTED", 2, "WITHDRAWN", 1).entrySet()) {
			for (int index = 0; index < entry.getValue(); index++) {
				jdbc.update("""
					INSERT INTO recruitment_application (id, club_id, recruitment_id, account_id, applicant_name, status,
						choices, answers, submitted_at, withdrawn_at, created_at, updated_at, version)
					VALUES (?, ?, ?, ?, 'Ứng viên mẫu', ?, '[]', '[]', now(),
						CASE WHEN ? = 'WITHDRAWN' THEN now() END, now(), now(), 0)
					""", UUID.randomUUID(), club.id(), recruitmentId, clubs.account("Ứng viên mẫu"), entry.getKey(),
					entry.getKey());
			}
		}
	}

	private static final NavCountsResponse.Items NOTHING = new NavCountsResponse.Items(0, 0, 0, 0, 0, 0, 0, 0, 0);

	private static final NavCountsResponse.Detail NO_DETAIL = new NavCountsResponse.Detail(0, 0, 0, 0, 0, 0, 0, 0);

	private record Busy(UUID id, UUID presidentId, UUID treasurerId, UUID memberId) {
	}

}
