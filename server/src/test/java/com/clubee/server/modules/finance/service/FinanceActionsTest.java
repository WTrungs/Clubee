package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FinanceActionsTest {

	private final UUID proposerId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Test
	void proposerOnlyWithdrawsOwnProposal() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 50_000);

		assertThat(FinanceActions.transactionActions(
			FinanceFixtures.viewer(proposerId, FinanceFixtures.president()), proposal, fund))
			.containsExactly("WITHDRAW");
		assertThat(FinanceActions.transactionActions(
			FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.president()), proposal, fund))
			.containsExactly("APPROVE", "REJECT");
		assertThat(FinanceActions.transactionActions(FinanceFixtures.viewer(UUID.randomUUID(), Set.of()), proposal,
			fund)).isEmpty();
	}

	@Test
	void approvedExpenseIsPostedByTreasurerAndCancelledByProposerOrBoard() {
		FinanceTransaction expense = FinanceFixtures.proposal(fund, proposerId, 50_000);
		expense.approve(UUID.randomUUID(), NOW);

		assertThat(FinanceActions.transactionActions(
			FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.treasurer()), expense, fund))
			.containsExactly("POST", "CANCEL");
		assertThat(FinanceActions.transactionActions(FinanceFixtures.viewer(proposerId, Set.of()), expense, fund))
			.containsExactly("CANCEL");
		assertThat(FinanceActions.needsAction(List.of("POST"))).isTrue();
		assertThat(FinanceActions.needsAction(List.of("CANCEL", "WITHDRAW"))).isFalse();
	}

	@Test
	void decreaseNeedsAdjustmentApprovalAndPostedEntriesCanBeAdjusted() {
		FinanceTransaction income = FinanceFixtures.income(fund, UUID.randomUUID(), 300_000);
		FinanceTransaction decrease = FinanceFixtures.decrease(fund, income, proposerId, 20_000);
		FinanceViewer withoutAdjustmentApproval = FinanceFixtures.viewer(UUID.randomUUID(), Set.of(Permission.FIN_04));

		assertThat(FinanceActions.approvalOf(decrease)).isEqualTo(Permission.FIN_06);
		assertThat(FinanceActions.transactionActions(withoutAdjustmentApproval, decrease, fund)).isEmpty();
		assertThat(FinanceActions.transactionActions(
			FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.treasurer()), income, fund))
			.containsExactly("ADJUST");
		assertThat(FinanceActions.adjustable(income, fund)).isTrue();
	}

	@Test
	void fundActionsFollowRoles() {
		assertThat(FinanceActions.fundActions(FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.treasurer()),
			fund, true)).containsExactly("RECORD_INCOME", "PROPOSE_EXPENSE", "PROPOSE_ADVANCE", "VIEW_REQUESTS",
				"VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(
			FinanceFixtures.viewer(UUID.randomUUID(), Set.of(), FinanceFixtures.departmentLead()), fund, true))
			.containsExactly("PROPOSE_EXPENSE", "PROPOSE_ADVANCE", "VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(FinanceFixtures.viewer(UUID.randomUUID(), Set.of()), fund, false))
			.isEmpty();
	}

	@Test
	void dissolvedClubKeepsOnlyViewActions() {
		FinanceViewer treasurer = FinanceFixtures.dissolvedViewer(UUID.randomUUID(), FinanceFixtures.treasurer());
		FinanceTransaction approved = FinanceFixtures.proposal(fund, proposerId, 50_000);
		approved.approve(UUID.randomUUID(), NOW);
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 50_000);
		FinanceTransaction income = FinanceFixtures.income(fund, UUID.randomUUID(), 10_000);

		assertThat(FinanceActions.fundActions(treasurer, fund, true)).containsExactly("VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.transactionActions(treasurer, approved, fund)).isEmpty();
		assertThat(FinanceActions.transactionActions(treasurer, proposal, fund)).isEmpty();
		assertThat(FinanceActions.transactionActions(treasurer, income, fund)).isEmpty();
		assertThat(FinanceActions.transactionActions(FinanceFixtures.dissolvedViewer(proposerId, Set.of()), proposal,
			fund)).isEmpty();
	}

	@Test
	void pendingIsHiddenFromPlainMembersExceptTheirOwn() {
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 50_000);
		FinanceTransaction income = FinanceFixtures.income(fund, UUID.randomUUID(), 10_000);
		FinanceViewer member = FinanceFixtures.viewer(UUID.randomUUID(), Set.of());

		assertThat(member.canViewTransaction(proposal, fund, null)).isFalse();
		assertThat(member.canViewTransaction(income, fund, null)).isTrue();
		assertThat(FinanceFixtures.viewer(proposerId, Set.of()).canViewTransaction(proposal, fund, null)).isTrue();
		assertThat(FinanceFixtures.viewer(UUID.randomUUID(), Set.of(Permission.FIN_15))
			.canViewTransaction(proposal, fund, null)).isTrue();
	}

}
