package com.clubee.server.modules.contribution.service;

import static com.clubee.server.modules.contribution.service.ContributionFixtures.BOARD;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.CLUB_ID;
import static com.clubee.server.modules.contribution.service.ContributionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.dto.AdjustContributionRequest;
import com.clubee.server.modules.contribution.dto.ContributionMemberPageResponse;
import com.clubee.server.modules.contribution.dto.ContributionRecordResponse;
import com.clubee.server.modules.contribution.dto.ContributionSummaryResponse;
import com.clubee.server.modules.contribution.dto.LeaderboardResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.SourceTotalResponse;
import com.clubee.server.modules.contribution.entity.ContributionRecord;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.SourceTotalRow;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.org.api.MemberDepartments;
import com.clubee.server.modules.report.api.ReportPeriodApi;
import com.clubee.server.modules.report.api.ReportPeriodQuery;
import com.clubee.server.modules.report.api.ReportRange;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionServiceTest {

	private static final ReportPeriodQuery DECEMBER = new ReportPeriodQuery("MONTH", "2026-12", null, null);

	private static final ReportRange RANGE = new ReportRange("Tháng 12/2026", LocalDate.of(2026, 12, 1),
		LocalDate.of(2026, 12, 31));

	private final UUID presidentId = UUID.randomUUID();

	private final UUID anId = UUID.randomUUID();

	private final UUID binhId = UUID.randomUUID();

	private final UUID chiId = UUID.randomUUID();

	private final Map<UUID, String> names = new LinkedHashMap<>();

	@Mock
	private ContributionGate gate;

	@Mock
	private ContributionRecordRepository recordRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private ReportPeriodApi periodApi;

	@Mock
	private ContributionPeople people;

	@Mock
	private MemberDepartments departments;

	private ContributionService service;

	@Mock
	private AuditTrail auditTrail;

	@Mock
	private Notifier notifier;

	@BeforeEach
	void setUp() {
		service = new ContributionService(gate, recordRepository, membershipQuery, clubQuery, periodApi, people,
			departments, auditTrail, notifier, Clock.fixed(NOW, ClockConfig.ZONE));
		names.put(presidentId, "Lê Chủ Nhiệm");
		names.put(anId, "Nguyễn Văn An");
		names.put(binhId, "Đỗ Thị Bình");
		names.put(chiId, "Trần Chi");
		lenient().when(departments.namesOf(eq(CLUB_ID), any())).thenReturn(Map.of(binhId, "Âm nhạc"));
		when(gate.enter(CLUB_ID, presidentId)).thenReturn(ContributionFixtures.viewer(presidentId, BOARD));
		when(gate.enter(CLUB_ID, anId)).thenReturn(ContributionFixtures.viewer(anId, Set.of()));
		when(gate.enter(CLUB_ID.toString(), anId)).thenReturn(ContributionFixtures.viewer(anId, Set.of()));
		for (UUID id : names.keySet()) {
			when(membershipQuery.findCurrent(CLUB_ID, id)).thenReturn(Optional.of(ContributionFixtures.member(id)));
			when(membershipQuery.hasJoined(CLUB_ID, id)).thenReturn(true);
		}
		when(membershipQuery.findByStatuses(CLUB_ID, MemberStatus.ROSTER)).thenReturn(names.keySet().stream()
			.map(ContributionFixtures::member)
			.toList());
		when(people.of(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().filter(id -> id != null).distinct().collect(Collectors.toMap(id -> id,
				id -> new PersonRefResponse(id, names.getOrDefault(id, "Người khác"))));
		});
		when(periodApi.resolve(CLUB_ID, DECEMBER)).thenReturn(RANGE);
		when(recordRepository.save(any())).thenAnswer(invocation -> ContributionFixtures.persisted(
			invocation.getArgument(0)));
	}

	@Test
	void adjustChecksPermissionThenDissolvedThenFields() {
		AdjustContributionRequest valid = new AdjustContributionRequest(anId.toString(), 5, "Hỗ trợ trực sự kiện");

		assertThatThrownBy(() -> service.adjust(CLUB_ID, anId, valid))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
				assertThat(error.getDetailKey()).isEqualTo("error.contribution.forbidden.adjust");
			});
		UUID dissolvedBoard = UUID.randomUUID();
		when(gate.enter(CLUB_ID, dissolvedBoard)).thenReturn(ContributionFixtures.dissolvedViewer(dissolvedBoard,
			BOARD));
		assertThatThrownBy(() -> service.adjust(CLUB_ID, dissolvedBoard, new AdjustContributionRequest(null, 0, "")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_DISSOLVED));
		assertThatThrownBy(() -> service.adjust(CLUB_ID, presidentId,
			new AdjustContributionRequest(UUID.randomUUID().toString(), 0, "  ngắn ")))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getFieldErrorKeys()).containsOnlyKeys("userId", "points", "reason");
			});
		assertThatThrownBy(() -> service.adjust(CLUB_ID, presidentId,
			new AdjustContributionRequest(anId.toString(), 101, "Lý do đủ dài")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("points"));
		assertThatThrownBy(() -> service.adjust(CLUB_ID, presidentId,
			new AdjustContributionRequest(anId.toString(), 2.5, "Lý do đủ dài")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("points"));
		verify(recordRepository, never()).save(any());
	}

	@Test
	void adjustRecordsManualEntryWithAdjuster() {
		ContributionRecordResponse record = service.adjust(CLUB_ID, presidentId,
			new AdjustContributionRequest(anId.toString(), -3, "  Vắng họp không báo  "));

		assertThat(record.source()).isEqualTo(ContributionSource.MANUAL);
		assertThat(record.points()).isEqualTo(-3);
		assertThat(record.detail()).isEqualTo("Trừ điểm");
		assertThat(record.refLabel()).isEqualTo("Điều chỉnh thủ công");
		assertThat(record.ref()).isNull();
		assertThat(record.reason()).isEqualTo("Vắng họp không báo");
		assertThat(record.person().fullName()).isEqualTo("Nguyễn Văn An");
		assertThat(record.adjustedBy().fullName()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(record.at()).isEqualTo(NOW);
		ArgumentCaptor<AuditRecord> logged = ArgumentCaptor.forClass(AuditRecord.class);
		verify(auditTrail).record(logged.capture());
		assertThat(logged.getValue().action()).isEqualTo("ADJUST_CONTRIBUTION");
		assertThat(logged.getValue().objectType()).isEqualTo(AuditObjectType.CONTRIBUTION);
		assertThat(logged.getValue().objectLabel()).isEqualTo("Nguyễn Văn An");
		assertThat(logged.getValue().after()).containsExactly(entry("userId", anId.toString()), entry("points", -3));
		assertThat(logged.getValue().reason()).isEqualTo("Vắng họp không báo");
		ArgumentCaptor<Notice> notice = ArgumentCaptor.forClass(Notice.class);
		verify(notifier).notify(eq(List.of(anId)), notice.capture());
		assertThat(notice.getValue().category()).isEqualTo(NotificationCategory.MEMBERSHIP);
		assertThat(notice.getValue().title()).isEqualTo("Bạn được trừ 3 điểm đóng góp");
		assertThat(notice.getValue().body()).isEqualTo("Lý do: Vắng họp không báo");
		assertThat(notice.getValue().actorId()).isEqualTo(presidentId);
	}

	@Test
	void membersSortByPointsThenNameAndSearchIgnoresMarks() {
		givenTotals(
			new SourceTotalRow(anId, ContributionSource.MANUAL, 5, 1),
			new SourceTotalRow(anId, ContributionSource.ATTENDANCE, 10, 2),
			new SourceTotalRow(binhId, ContributionSource.ATTENDANCE, 15, 3),
			new SourceTotalRow(chiId, ContributionSource.TASK, 8, 1));

		ContributionMemberPageResponse page = service.members(CLUB_ID, presidentId, DECEMBER, null, 0);

		assertThat(page.content()).extracting(row -> row.person().fullName())
			.containsExactly("Đỗ Thị Bình", "Nguyễn Văn An", "Trần Chi", "Lê Chủ Nhiệm");
		assertThat(page.content().get(1).bySource()).containsExactly(
			new SourceTotalResponse(ContributionSource.ATTENDANCE, 10, 2),
			new SourceTotalResponse(ContributionSource.MANUAL, 5, 1));
		assertThat(page.content().getLast().total()).isZero();
		assertThat(page.content().getLast().bySource()).isEmpty();
		assertThat(page.content().getFirst().departmentName()).isEqualTo("Âm nhạc");
		assertThat(page.range()).isEqualTo(RANGE);
		assertThat(page.size()).isEqualTo(20);
		assertThat(service.members(CLUB_ID, presidentId, DECEMBER, "do thi binh", 0).content())
			.singleElement().satisfies(row -> assertThat(row.person().id()).isEqualTo(binhId));
		assertThatThrownBy(() -> service.members(CLUB_ID, anId, DECEMBER, null, 0))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.contribution.forbidden.view"));
	}

	@Test
	void periodBoundsFollowVietnamDays() {
		givenTotals();

		service.members(CLUB_ID, presidentId, DECEMBER, null, 0);

		verify(recordRepository).totalsOf(CLUB_ID, Instant.parse("2026-11-30T17:00:00Z"),
			Instant.parse("2026-12-31T17:00:00Z"));
	}

	@Test
	void tiesShareRankAndLeaderboardNeedsSettingForMembers() {
		givenTotals(
			new SourceTotalRow(anId, ContributionSource.ATTENDANCE, 10, 1),
			new SourceTotalRow(binhId, ContributionSource.ATTENDANCE, 10, 1),
			new SourceTotalRow(chiId, ContributionSource.TASK, 4, 1));

		assertThatThrownBy(() -> service.leaderboard(CLUB_ID, anId, DECEMBER))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.LEADERBOARD_DISABLED));

		LeaderboardResponse board = service.leaderboard(CLUB_ID, presidentId, DECEMBER);
		assertThat(board.rows()).extracting(row -> row.rank()).containsExactly(1, 1, 3, 4);
		assertThat(board.me().person().id()).isEqualTo(presidentId);
		assertThat(board.me().isMe()).isTrue();
		assertThat(board.me().rank()).isEqualTo(4);

		when(clubQuery.contributionLeaderboardEnabled(CLUB_ID)).thenReturn(true);
		LeaderboardResponse memberView = service.leaderboard(CLUB_ID, anId, DECEMBER);
		assertThat(memberView.me().rank()).isEqualTo(1);
		assertThat(memberView.rows()).filteredOn(row -> row.isMe()).hasSize(1);
	}

	@Test
	void rankingCoversEveryRowBeyondTheFirstFifty() {
		List<MemberTotal> rows = new ArrayList<>();
		for (int index = 0; index < 60; index++) {
			rows.add(new MemberTotal(new PersonRefResponse(UUID.randomUUID(), "Người " + index), null, 100 - index,
				List.of()));
		}
		List<RankedMember> ranked = ContributionService.ranked(rows);
		assertThat(ranked).hasSize(60);
		assertThat(ranked.getLast().rank()).isEqualTo(60);
	}

	@Test
	void summaryListsNewestFirstWithTotalsBySource() {
		ContributionRecord manual = ContributionFixtures.persisted(ContributionRecord.manual(CLUB_ID, anId, 5,
			"Hỗ trợ", presidentId, Instant.parse("2026-12-10T02:00:00Z")));
		ContributionRecord attendance = ContributionFixtures.persisted(ContributionRecord.automatic(CLUB_ID, anId,
			ContributionSource.ATTENDANCE, ContributionRefType.SESSION, UUID.randomUUID(), null, "Họp tháng (05/12/2026)",
			"Có mặt", 10, UUID.randomUUID(), Instant.parse("2026-12-05T12:00:00Z")));
		when(recordRepository
			.findByClubIdAndAccountIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(
				eq(CLUB_ID), eq(anId), any(), any()))
			.thenReturn(List.of(manual, attendance));

		ContributionSummaryResponse mine = service.mine(anId, CLUB_ID.toString(), DECEMBER);

		assertThat(mine.person().fullName()).isEqualTo("Nguyễn Văn An");
		assertThat(mine.total()).isEqualTo(15);
		assertThat(mine.bySource()).extracting(SourceTotalResponse::source)
			.containsExactly(ContributionSource.ATTENDANCE, ContributionSource.MANUAL);
		assertThat(mine.records()).extracting(ContributionRecordResponse::points).containsExactly(5, 10);
		assertThat(mine.records().get(0).adjustedBy().fullName()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(mine.records().get(1).ref().type()).isEqualTo(ContributionRefType.SESSION);
		assertThat(mine.records().get(1).adjustedBy()).isNull();
	}

	@Test
	void memberDetailNeedsBoardAndSomeoneWhoJoined() {
		when(recordRepository
			.findByClubIdAndAccountIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(
				any(), any(), any(), any()))
			.thenReturn(List.of());

		assertThat(service.member(CLUB_ID, presidentId, anId.toString(), DECEMBER).total()).isZero();
		assertThatThrownBy(() -> service.member(CLUB_ID, anId, binhId.toString(), DECEMBER))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		for (String userId : new String[] { UUID.randomUUID().toString(), "khong-hop-le" }) {
			assertThatThrownBy(() -> service.member(CLUB_ID, presidentId, userId, DECEMBER))
				.isInstanceOfSatisfying(BusinessException.class,
					error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.MEMBER_NOT_FOUND));
		}
		verify(periodApi, never()).resolve(eq(CLUB_ID), eq(new ReportPeriodQuery(null, null, null, null)));
	}

	private void givenTotals(SourceTotalRow... rows) {
		when(recordRepository.totalsOf(eq(CLUB_ID), any(), any())).thenReturn(List.of(rows));
	}

}
