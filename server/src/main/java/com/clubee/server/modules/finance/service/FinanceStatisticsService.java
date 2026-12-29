package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.api.ClubFinanceTotals;
import com.clubee.server.modules.finance.api.EventFundTotals;
import com.clubee.server.modules.finance.api.FinanceStatistics;
import com.clubee.server.modules.finance.api.PersonalDues;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.Flow;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FinanceStatisticsService implements FinanceStatistics {

	private final FinanceTransactionRepository transactionRepository;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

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

	@Override
	@Transactional(readOnly = true)
	public List<PersonalDues> duesOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to) {
		Map<UUID, DuesCampaign> campaigns = campaignRepository.findByClubIdAndDueOnBetween(clubId, from, to).stream()
			.collect(Collectors.toMap(DuesCampaign::getId, Function.identity()));
		if (campaigns.isEmpty()) {
			return List.of();
		}
		return itemRepository.findByAccountIdAndCampaignIdIn(accountId, campaigns.keySet()).stream()
			.map(item -> {
				DuesCampaign campaign = campaigns.get(item.getCampaignId());
				return new PersonalDues(campaign.getId(), campaign.getName(), campaign.getDueOn(), item.getAmountDue(),
					item.getPaidAmount(), item.status().name());
			})
			.sorted(Comparator.comparing(PersonalDues::dueOn).reversed()
				.thenComparing(PersonalDues::name, DuesService.nameOrder()))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<EventFundTotals> eventFund(UUID eventId) {
		return fundRepository.findByEventId(eventId).map(fund -> {
			FundFlowTotals flows = transactionRepository.flowsOf(fund.getId());
			return new EventFundTotals(flows.income() - flows.expense(), flows.income(), flows.expense(),
				flows.pendingCount(), flows.pendingAmount(),
				advanceRepository.countByFundIdAndStatusIn(fund.getId(), AdvanceStatus.OPEN));
		});
	}

}
