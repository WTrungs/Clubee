package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FlowTotal;
import com.clubee.server.modules.finance.repository.FundKindBalance;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinanceStatisticsServiceTest {

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	@Mock
	private FinanceTransactionRepository transactionRepository;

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

}
