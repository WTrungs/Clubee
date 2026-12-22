package com.clubee.server.modules.finance.service;

import com.clubee.server.common.text.MoneyText;
import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FinanceAudit {

	static final String CREATE_TRANSACTION = "CREATE_TRANSACTION";

	static final String CHANGE_TRANSACTION_STATUS = "CHANGE_TRANSACTION_STATUS";

	private static final Map<TransactionType, String> KINDS = new EnumMap<>(Map.of(TransactionType.INCOME,
		"Khoản thu", TransactionType.EXPENSE, "Khoản chi", TransactionType.ADJUSTMENT, "Điều chỉnh",
		TransactionType.TRANSFER, "Chuyển quỹ"));

	private final AuditTrail auditTrail;

	private final FundEvents fundEvents;

	void created(FinanceTransaction transaction, Fund fund, UUID actorId) {
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("status", transaction.getStatus().name());
		after.put("amount", transaction.getAmount());
		auditTrail.record(new AuditRecord(transaction.getClubId(), actorId, CREATE_TRANSACTION,
			AuditObjectType.TRANSACTION, transaction.getId().toString(), labelOf(transaction, fund), null, after, null));
	}

	void statusChanged(FinanceTransaction transaction, Fund fund, TransactionStatus from, UUID actorId,
		String reason) {
		if (from == transaction.getStatus()) {
			return;
		}
		auditTrail.record(new AuditRecord(transaction.getClubId(), actorId, CHANGE_TRANSACTION_STATUS,
			AuditObjectType.TRANSACTION, transaction.getId().toString(), labelOf(transaction, fund),
			Map.of("status", from.name()), Map.of("status", transaction.getStatus().name()), reason));
	}

	private String labelOf(FinanceTransaction transaction, Fund fund) {
		return KINDS.get(transaction.getType()) + " " + MoneyText.format(transaction.getAmount()) + " ở "
			+ fundEvents.nameOf(fund) + ": " + transaction.getDescription();
	}

}
