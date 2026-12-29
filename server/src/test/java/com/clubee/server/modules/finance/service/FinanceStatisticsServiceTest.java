package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.finance.api.EventFundTotals;
import com.clubee.server.modules.finance.api.PersonalDues;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FlowTotal;
import com.clubee.server.modules.finance.repository.FundFlowTotals;
import com.clubee.server.modules.finance.repository.FundKindBalance;
import com.clubee.server.modules.finance.repository.FundRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FinanceStatisticsServiceTest {

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private DuesCampaignRepository campaignRepository;

	@Mock
	private DuesItemRepository itemRepository;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	@InjectMocks
	private FinanceStatisticsService service;

	@Test
	void clubTotalsSplitFlowsAndBalances() {
		when(transactionRepository.sumReportable(CLUB_ID, FROM, TO))
			.thenReturn(List.of(new FlowTotal(Flow.IN, 500_000L), new FlowTotal(Flow.OUT, 700_000L)));
		when(transactionRepository.balancesByKind(CLUB_ID)).thenReturn(List.of(
			new FundKindBalance(FundKind.GENERAL, 900_000L), new FundKindBalance(FundKind.EVENT, 150_000L)));

		assertThat(service.clubTotals(CLUB_ID, FROM, TO))
			.isEqualTo(new ClubFinanceTotals(500_000, 700_000, -200_000, 900_000, 150_000));
	}

	@Test
	void clubWithoutTransactionsHasZeroTotals() {
		when(transactionRepository.sumReportable(CLUB_ID, FROM, TO)).thenReturn(List.of());
		when(transactionRepository.balancesByKind(CLUB_ID)).thenReturn(List.of());

		assertThat(service.clubTotals(CLUB_ID, FROM, TO)).isEqualTo(new ClubFinanceTotals(0, 0, 0, 0, 0));
	}

	@Test
	void duesOfListsCampaignsByLatestDueDate() {
		UUID accountId = UUID.randomUUID();
		DuesCampaign early = campaign("Áo CLB", 120_000, LocalDate.of(2026, 12, 5));
		DuesCampaign late = campaign("Học kỳ 1", 50_000, LocalDate.of(2026, 12, 20));
		DuesItem partial = DuesItem.snapshot(early, UUID.randomUUID(), accountId, "Nguyễn An", null);
		partial.recordPayment(20_000);
		DuesItem unpaid = DuesItem.snapshot(late, UUID.randomUUID(), accountId, "Nguyễn An", null);
		when(campaignRepository.findByClubIdAndDueOnBetween(CLUB_ID, FROM, TO)).thenReturn(List.of(early, late));
		when(itemRepository.findByAccountIdAndCampaignIdIn(accountId, Set.of(early.getId(), late.getId())))
			.thenReturn(List.of(partial, unpaid));

		assertThat(service.duesOf(CLUB_ID, accountId, FROM, TO)).containsExactly(
			new PersonalDues(late.getId(), "Học kỳ 1", LocalDate.of(2026, 12, 20), 50_000, 0, "UNPAID"),
			new PersonalDues(early.getId(), "Áo CLB", LocalDate.of(2026, 12, 5), 120_000, 20_000, "PARTIAL"));
	}

	@Test
	void campaignsDueTogetherFollowVietnameseOrder() {
		UUID accountId = UUID.randomUUID();
		LocalDate dueOn = LocalDate.of(2026, 12, 20);
		List<DuesCampaign> campaigns = List.of(campaign("Quỹ học kỳ", 50_000, dueOn), campaign("Áo CLB", 120_000, dueOn));
		when(campaignRepository.findByClubIdAndDueOnBetween(CLUB_ID, FROM, TO)).thenReturn(campaigns);
		when(itemRepository.findByAccountIdAndCampaignIdIn(accountId,
			Set.of(campaigns.getFirst().getId(), campaigns.getLast().getId())))
			.thenReturn(campaigns.stream()
				.map(item -> DuesItem.snapshot(item, UUID.randomUUID(), accountId, "Nguyễn An", null))
				.toList());

		assertThat(service.duesOf(CLUB_ID, accountId, FROM, TO)).extracting(PersonalDues::name)
			.containsExactly("Áo CLB", "Quỹ học kỳ");
	}

	@Test
	void eventFundSeparatesPostedFlowsFromPendingOnes() {
		UUID eventId = UUID.randomUUID();
		Fund fund = FinanceFixtures.generalFund();
		when(fundRepository.findByEventId(eventId)).thenReturn(Optional.of(fund));
		when(transactionRepository.flowsOf(fund.getId())).thenReturn(new FundFlowTotals(300_000L, 100_000L, 2L, 50_000L));
		when(advanceRepository.countByFundIdAndStatusIn(fund.getId(), AdvanceStatus.OPEN)).thenReturn(1L);

		assertThat(service.eventFund(eventId))
			.contains(new EventFundTotals(200_000, 300_000, 100_000, 2, 50_000, 1));
	}

	@Test
	void eventWithoutFundHasNoTotals() {
		UUID eventId = UUID.randomUUID();
		when(fundRepository.findByEventId(eventId)).thenReturn(Optional.empty());

		assertThat(service.eventFund(eventId)).isEmpty();
	}

	private static DuesCampaign campaign(String name, long amount, LocalDate dueOn) {
		DuesCampaign campaign = DuesCampaign.open(CLUB_ID, name, amount, dueOn, UUID.randomUUID(),
			FinanceFixtures.NOW);
		ReflectionTestUtils.setField(campaign, "id", UUID.randomUUID());
		return campaign;
	}

}
