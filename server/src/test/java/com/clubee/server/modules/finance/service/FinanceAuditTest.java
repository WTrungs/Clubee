package com.clubee.server.modules.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.clubee.server.modules.audit.api.AuditObjectType;
import com.clubee.server.modules.audit.api.AuditRecord;
import com.clubee.server.modules.audit.api.AuditTrail;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinanceAuditTest {

	private final Fund fund = FinanceFixtures.generalFund();

	private final UUID proposerId = UUID.randomUUID();

	@Mock
	private AuditTrail auditTrail;

	@Test
	void creationIsLoggedWithKindAmountFundAndDescription() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 400_000);

		new FinanceAudit(auditTrail, FinanceFixtures.fundEvents()).created(proposal, fund, proposerId);

		AuditRecord record = logged();
		assertThat(record.clubId()).isEqualTo(FinanceFixtures.CLUB_ID);
		assertThat(record.action()).isEqualTo("CREATE_TRANSACTION");
		assertThat(record.objectType()).isEqualTo(AuditObjectType.TRANSACTION);
		assertThat(record.objectId()).isEqualTo(proposal.getId().toString());
		assertThat(record.objectLabel()).isEqualTo("Khoản chi 400.000 đ ở Quỹ chung: Mua dây đàn");
		assertThat(record.before()).isNull();
		assertThat(record.after()).containsExactly(Map.entry("status", "PROPOSED"), Map.entry("amount", 400_000L));
	}

	@Test
	void eventFundIsLoggedUnderTheEventName() {
		UUID eventId = UUID.randomUUID();
		Fund eventFund = FinanceFixtures.eventFund(eventId);

		new FinanceAudit(auditTrail, FinanceFixtures.fundEvents(FinanceFixtures.event(eventId, "Đêm nhạc", "ENDED")))
			.created(FinanceFixtures.income(eventFund, proposerId, 150_000), eventFund, proposerId);

		assertThat(logged().objectLabel()).isEqualTo("Khoản thu 150.000 đ ở Quỹ Đêm nhạc: Tài trợ");
	}

	@Test
	void statusChangeIsLoggedOnlyWhenStatusMoves() {
		FinanceTransaction income = FinanceFixtures.income(fund, proposerId, 150_000);
		FinanceAudit audit = new FinanceAudit(auditTrail, FinanceFixtures.fundEvents());

		audit.statusChanged(income, fund, TransactionStatus.POSTED, proposerId, null);
		verify(auditTrail, never()).record(any());

		audit.statusChanged(income, fund, TransactionStatus.PROPOSED, proposerId, "Đã kiểm");
		AuditRecord record = logged();
		assertThat(record.action()).isEqualTo("CHANGE_TRANSACTION_STATUS");
		assertThat(record.objectLabel()).isEqualTo("Khoản thu 150.000 đ ở Quỹ chung: Tài trợ");
		assertThat(record.before()).containsExactly(Map.entry("status", "PROPOSED"));
		assertThat(record.after()).containsExactly(Map.entry("status", "POSTED"));
		assertThat(record.reason()).isEqualTo("Đã kiểm");
	}

	private AuditRecord logged() {
		ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
		verify(auditTrail).record(captor.capture());
		return captor.getValue();
	}

}
