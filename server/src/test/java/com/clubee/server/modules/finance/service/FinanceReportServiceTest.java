package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.finance.dto.FinanceReportResponse;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.UnpaidDuesRowResponse;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.report.service.ReportPeriodService;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinanceReportServiceTest {

	private final UUID presidentId = UUID.randomUUID();

	private final UUID treasurerId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private FinanceGate gate;

	@Mock
	private ClubQuery clubQuery;

	@Mock
	private TermApi termApi;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	@Mock
	private DuesCampaignRepository campaignRepository;

	@Mock
	private DuesItemRepository itemRepository;

	@Mock
	private FinanceViews views;

	private FinanceReportService service;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(NOW, ClockConfig.ZONE);
		service = new FinanceReportService(gate, new ReportPeriodService(clubQuery, termApi, membershipQuery, clock),
			transactionRepository, fundRepository, advanceRepository, campaignRepository, itemRepository, views, clock);
		when(clubQuery.find(CLUB_ID)).thenReturn(Optional.of(new ClubSnapshot(CLUB_ID, "CLB Guitar",
			LocalDate.of(2020, 9, 1), false)));
		givenViewer(presidentId, FinanceFixtures.president());
		givenViewer(treasurerId, FinanceFixtures.treasurer());
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of());
		when(fundRepository.findByIdIn(any())).thenReturn(List.of(fund));
		when(views.people(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return ids.stream().distinct().collect(Collectors.toMap(Function.identity(),
				id -> new PersonRefResponse(id, "Trần Quỹ")));
		});
	}

	@Test
	void onlyBoardWithReportPermissionSeesReport() {
		UUID memberId = UUID.randomUUID();
		givenViewer(memberId, Set.of(Permission.FIN_01));

		assertThatThrownBy(() -> service.periods(CLUB_ID, memberId))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.viewReport"));
	}

	@Test
	void invalidConditionsAreReportedPerField() {
		assertThatThrownBy(() -> service.report(CLUB_ID, presidentId, new ReportQuery(null, null, null, null,
			"FUND_TRANSFER", "event-1")))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsOnlyKeys("period", "category", "eventId"));
		assertThatThrownBy(() -> service.report(CLUB_ID, presidentId, custom("2026-12-31", "2026-01-01")))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsEntry("to", "validation.report.toBeforeFrom"));
		assertThatThrownBy(() -> service.report(CLUB_ID, presidentId, custom("2020-01-01", "2025-01-02")))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsEntry("to", "validation.report.tooLong"));
		assertThatThrownBy(() -> service.report(CLUB_ID, presidentId,
			new ReportQuery("MONTH", "2024-01", null, null, null, null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("key"));
	}

	@Test
	void reportSumsPostedRowsByCategoryMonthAndFlagsSelfApprovedExpenses() {
		FinanceTransaction november = posted(FinanceTransaction.income(fund, 100_000, FinanceCategory.SPONSORSHIP,
			"Tài trợ", LocalDate.of(2026, 11, 20), treasurerId, NOW));
		FinanceTransaction december = posted(FinanceTransaction.income(fund, 500_000, FinanceCategory.SPONSORSHIP,
			"Tài trợ áo", LocalDate.of(2026, 12, 2), treasurerId, NOW));
		FinanceTransaction expense = FinanceFixtures.proposal(fund, UUID.randomUUID(), 200_000);
		expense.approve(treasurerId, NOW);
		expense.post(treasurerId, 200_000, 200_000, LocalDate.of(2026, 12, 5), null, NOW);
		FinanceTransaction refund = posted(FinanceTransaction.adjustment(fund, expense, Flow.IN, 50_000, "Hoàn tiền",
			treasurerId, LocalDate.of(2026, 12, 10), NOW));
		when(transactionRepository.findReportable(CLUB_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31)))
			.thenReturn(List.of(november, december, expense, refund));

		FinanceReportResponse report = service.report(CLUB_ID, presidentId, custom("2026-11-01", "2026-12-31"));

		assertThat(report.totalIncome()).isEqualTo(650_000);
		assertThat(report.totalExpense()).isEqualTo(200_000);
		assertThat(report.net()).isEqualTo(450_000);
		assertThat(report.byCategory()).containsExactly(
			new FinanceReportResponse.CategoryRow(FinanceCategory.SPONSORSHIP, 600_000, 0),
			new FinanceReportResponse.CategoryRow(FinanceCategory.EQUIPMENT, 50_000, 200_000));
		assertThat(report.byMonth()).containsExactly(new FinanceReportResponse.MonthRow("2026-11", 100_000, 0),
			new FinanceReportResponse.MonthRow("2026-12", 550_000, 200_000));
		assertThat(report.byFund()).containsExactly(
			new FinanceReportResponse.FundRow(fund.getId(), "Quỹ chung", null, 650_000, 200_000));
		assertThat(report.flagged()).singleElement().satisfies(row -> {
			assertThat(row.transactionId()).isEqualTo(expense.getId());
			assertThat(row.person().id()).isEqualTo(treasurerId);
		});

		FinanceReportResponse equipment = service.report(CLUB_ID, presidentId,
			new ReportQuery("CUSTOM", null, "2026-11-01", "2026-12-31", "EQUIPMENT", null));
		assertThat(equipment.totalIncome()).isEqualTo(50_000);
		assertThat(equipment.category()).isEqualTo(FinanceCategory.EQUIPMENT);
	}

	@Test
	void fiveYearRangeIsAcceptedAndTermKeysResolve() {
		UUID termId = UUID.randomUUID();
		when(termApi.listByClub(CLUB_ID)).thenReturn(List.of(new TermView(termId, CLUB_ID, "Nhiệm kỳ đầu tiên",
			LocalDate.of(2025, 9, 1), LocalDate.of(2026, 8, 31), TermStatus.RUNNING)));

		assertThat(service.report(CLUB_ID, presidentId, custom("2020-01-01", "2025-01-01")).to())
			.isEqualTo(LocalDate.of(2025, 1, 1));
		FinanceReportResponse term = service.report(CLUB_ID, presidentId,
			new ReportQuery("TERM", termId.toString(), null, null, null, null));
		assertThat(term.label()).isEqualTo("Nhiệm kỳ đầu tiên");
		assertThat(term.byMonth()).hasSize(12);
	}

	@Test
	void disbursementApprovedAndRecordedBySamePersonIsFlagged() {
		Advance advance = FinanceFixtures.advance(fund, UUID.randomUUID(), 120_000);
		advance.approve(treasurerId, NOW);
		FinanceTransaction disbursement = posted(FinanceTransaction.advanceDisbursement(fund, advance, "Tạm ứng",
			treasurerId, TODAY, NOW));
		when(transactionRepository.findReportable(CLUB_ID, TODAY, TODAY)).thenReturn(List.of(disbursement));

		FinanceReportResponse report = service.report(CLUB_ID, presidentId, custom(TODAY.toString(), TODAY.toString()));

		assertThat(report.flagged()).extracting(FinanceReportResponse.FlaggedRow::transactionId)
			.containsExactly(disbursement.getId());
	}

	@Test
	void monthKeyComesFromPeriodList() {
		when(transactionRepository.findReportable(CLUB_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
			.thenReturn(List.of());

		FinanceReportResponse report = service.report(CLUB_ID, presidentId,
			new ReportQuery("MONTH", "2026-12", null, null, null, null));

		assertThat(report.label()).isEqualTo("Tháng 12/2026");
		assertThat(report.byMonth()).hasSize(1);
	}

	@Test
	void unpaidDuesSortByDeadlineThenNameAndRejectForeignCampaign() {
		DuesCampaign early = campaign("Học kỳ 1", TODAY.minusDays(5));
		DuesCampaign late = campaign("Học kỳ 2", TODAY.plusDays(20));
		DuesItem binh = item(late, "Lê Bình");
		DuesItem an = item(early, "Nguyễn An");
		DuesItem anh = item(early, "Đỗ Anh");
		when(campaignRepository.findByClubId(CLUB_ID)).thenReturn(List.of(early, late));
		List<DuesItem> owing = List.of(binh, an, anh);
		when(itemRepository.findOwing(anyCollection())).thenAnswer(invocation -> {
			Collection<UUID> ids = invocation.getArgument(0);
			return owing.stream().filter(item -> ids.contains(item.getCampaignId())).toList();
		});

		PageResponse<UnpaidDuesRowResponse> page = service.unpaidDues(CLUB_ID, presidentId, null, 0, 20);

		assertThat(page.content()).extracting(row -> row.member().fullName())
			.containsExactly("Đỗ Anh", "Nguyễn An", "Lê Bình");
		assertThat(page.content().getFirst().overdue()).isTrue();
		assertThat(page.content().getLast().overdue()).isFalse();
		assertThat(service.unpaidDues(CLUB_ID, presidentId, late.getId().toString(), 0, 20).totalElements())
			.isEqualTo(1);
		assertThatThrownBy(() -> service.unpaidDues(CLUB_ID, presidentId, UUID.randomUUID().toString(), 0, 20))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);
	}

	private DuesCampaign campaign(String name, LocalDate dueOn) {
		DuesCampaign campaign = DuesCampaign.open(CLUB_ID, name, 50_000, dueOn, treasurerId, NOW);
		ReflectionTestUtils.setField(campaign, "id", UUID.randomUUID());
		return campaign;
	}

	private static DuesItem item(DuesCampaign campaign, String name) {
		DuesItem item = DuesItem.snapshot(campaign, UUID.randomUUID(), UUID.randomUUID(), name, null);
		ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
		return item;
	}

	private static ReportQuery custom(String from, String to) {
		return new ReportQuery("CUSTOM", null, from, to, null, null);
	}

	private static FinanceTransaction posted(FinanceTransaction transaction) {
		return FinanceFixtures.persisted(transaction);
	}

	private void givenViewer(UUID accountId, Set<Permission> permissions) {
		FinanceViewer viewer = FinanceFixtures.viewer(accountId, permissions);
		when(gate.enter(eq(CLUB_ID), eq(accountId))).thenReturn(viewer);
	}

}
