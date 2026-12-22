package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FlowTotal;
import com.clubee.server.modules.finance.repository.FundKindBalance;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FinanceStatisticsService implements FinanceStatistics {

	private final FinanceTransactionRepository transactionRepository;

	@Override
	@Transactional(readOnly = true)
	public ClubFinanceTotals clubTotals(UUID clubId, LocalDate from, LocalDate to) {
		Map<Flow, Long> flows = transactionRepository.sumReportable(clubId, from, to).stream()
			.collect(Collectors.toMap(FlowTotal::direction, FlowTotal::amount));
		Map<FundKind, Long> balances = transactionRepository.balancesByKind(clubId).stream()
			.collect(Collectors.toMap(FundKindBalance::kind, FundKindBalance::balance));
		long income = flows.getOrDefault(Flow.IN, 0L);
		long expense = flows.getOrDefault(Flow.OUT, 0L);
		return new ClubFinanceTotals(income, expense, income - expense, balances.getOrDefault(FundKind.GENERAL, 0L),
			balances.getOrDefault(FundKind.EVENT, 0L));
	}

}
