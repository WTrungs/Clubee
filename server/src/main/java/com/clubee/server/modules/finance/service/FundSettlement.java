package com.clubee.server.modules.finance.service;

import com.clubee.server.common.text.MoneyText;
import com.clubee.server.modules.finance.api.FundEvent;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.finance.service.SettlementShares.Share;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
@RequiredArgsConstructor
class FundSettlement {

	private final GeneralFunds generalFunds;

	private final FundRepository fundRepository;

	private final FinanceTransactionRepository transactionRepository;

	private final AdvanceRepository advanceRepository;

	private final FundEvents fundEvents;

	private final FinanceAudit financeAudit;

	private final FinanceNotices notices;

	private final Clock clock;

	Fund settle(FinanceViewer viewer, Fund fund, JsonNode requestedShares) {
		FundEvent event = fundEvents.eventOf(fund).orElse(null);
		SettlementRules.blockerOf(fund, event,
			advanceRepository.countByFundIdAndStatusIn(fund.getId(), AdvanceStatus.OPEN),
			transactionRepository.countByFundIdAndStatusIn(fund.getId(), TransactionStatus.PENDING))
			.ifPresent(blocker -> {
				throw blocker;
			});
		List<Share> shares = SettlementShares.parse(requestedShares, fundEvents.coHostsOf(fund));
		long balance = transactionRepository.balanceOf(fund.getId());
		SettlementShares.requireWithin(shares, balance);
		UUID actorId = viewer.accountId();
		LocalDate today = LocalDate.now(clock);
		Instant now = Instant.now(clock);
		long left = balance;
		for (Share share : shares) {
			String description = "Chia cho " + share.club().name() + " khi quyết toán"
				+ (share.note().isEmpty() ? "" : ": " + share.note());
			record(FinanceTransaction.coHostShare(fund, share.amount(), description, actorId, today, now), fund,
				actorId);
			notices.shareReceived(share.club().id(), viewer.club().name() + " chia " + MoneyText.format(share.amount())
				+ " cho CLB bạn khi quyết toán " + event.name(), share.note(), actorId);
			left -= share.amount();
		}
		if (left > 0) {
			record(FinanceTransaction.transfer(fund, generalFunds.ensure(fund.getClubId()), left, "Quyết toán "
				+ FundEvents.nameOf(fund, event) + ": chuyển số dư về Quỹ chung", actorId, today, now), fund, actorId);
		}
		fund.settle(actorId, now);
		return fundRepository.saveAndFlush(fund);
	}

	private void record(FinanceTransaction transaction, Fund fund, UUID actorId) {
		financeAudit.created(transactionRepository.saveAndFlush(transaction), fund, actorId);
	}

}
