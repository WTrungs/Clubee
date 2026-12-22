package com.clubee.server.modules.finance.service;

import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetGuard;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FinanceNoticeGuard implements NotificationTargetGuard {

	static final String TRANSACTION_HIDDEN = "error.notification.financeHidden";

	static final String ADVANCE_HIDDEN = "error.notification.advanceHidden";

	private final FinanceGate gate;

	private final FinanceTransactionRepository transactionRepository;

	private final FundRepository fundRepository;

	private final AdvanceRepository advanceRepository;

	@Override
	public Set<NotificationTargetType> types() {
		return EnumSet.of(NotificationTargetType.FINANCE, NotificationTargetType.ADVANCE);
	}

	@Override
	public Optional<String> denialOf(UUID accountId, NotificationTarget target) {
		if (target.clubId() == null) {
			return Optional.empty();
		}
		Optional<UUID> id = QueryParams.uuid(target.id());
		if (id.isEmpty()) {
			return Optional.empty();
		}
		return target.type() == NotificationTargetType.FINANCE ? transactionDenial(accountId, target.clubId(), id.get())
			: advanceDenial(accountId, target.clubId(), id.get());
	}

	private Optional<String> transactionDenial(UUID accountId, UUID clubId, UUID transactionId) {
		Optional<FinanceTransaction> transaction = transactionRepository.findByIdAndClubId(transactionId, clubId);
		Optional<Fund> fund = transaction.flatMap(found -> fundRepository.findByIdAndClubId(found.getFundId(), clubId));
		if (fund.isEmpty()) {
			return Optional.empty();
		}
		Fund target = transaction.get().getTargetFundId() == null ? null
			: fundRepository.findByIdAndClubId(transaction.get().getTargetFundId(), clubId).orElse(null);
		boolean visible = gate.tryEnter(clubId, accountId)
			.filter(viewer -> viewer.canViewTransaction(transaction.get(), fund.get(), target))
			.isPresent();
		return visible ? Optional.empty() : Optional.of(TRANSACTION_HIDDEN);
	}

	private Optional<String> advanceDenial(UUID accountId, UUID clubId, UUID advanceId) {
		Optional<Advance> advance = advanceRepository.findByIdAndClubId(advanceId, clubId);
		Optional<Fund> fund = advance.flatMap(found -> fundRepository.findByIdAndClubId(found.getFundId(), clubId));
		if (fund.isEmpty()) {
			return Optional.empty();
		}
		boolean visible = gate.tryEnter(clubId, accountId)
			.filter(viewer -> viewer.canViewAdvance(advance.get(), fund.get()))
			.isPresent();
		return visible ? Optional.empty() : Optional.of(ADVANCE_HIDDEN);
	}

}
