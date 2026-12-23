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
			fund, true, false, false)).containsExactly("RECORD_INCOME", "PROPOSE_EXPENSE", "PROPOSE_ADVANCE",
				"VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(
			FinanceFixtures.viewer(UUID.randomUUID(), Set.of(), FinanceFixtures.departmentLead()), fund, true,
			false, false))
			.containsExactly("PROPOSE_EXPENSE", "PROPOSE_ADVANCE", "VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(FinanceFixtures.viewer(UUID.randomUUID(), Set.of()), fund, false,
			false, false)).isEmpty();
	}

	@Test
	void eventFundIsRunByTheLeadAndSettledByTheTreasurer() {
		UUID eventId = UUID.randomUUID();
		Fund eventFund = FinanceFixtures.eventFund(eventId);
		FinanceViewer treasurer = FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.treasurer());
		FinanceViewer president = FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.president());
		FinanceViewer lead = FinanceFixtures.eventLead(UUID.randomUUID(), eventId);
		FinanceViewer staff = FinanceFixtures.outsider(UUID.randomUUID(), eventId);
		FinanceViewer departmentLead = FinanceFixtures.viewer(UUID.randomUUID(), Set.of(),
			FinanceFixtures.departmentLead());

		assertThat(FinanceActions.fundActions(lead, eventFund, true, false, true))
			.containsExactly("PROPOSE_EXPENSE", "PROPOSE_ADVANCE", "VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(lead, eventFund, true, true, true))
			.containsExactly("PROPOSE_EXPENSE", "VIEW_REQUESTS", "VIEW_ADVANCES");
		assertThat(FinanceActions.fundActions(staff, eventFund, false, false, true)).isEmpty();
		assertThat(FinanceActions.fundActions(departmentLead, eventFund, false, false, true)).isEmpty();
		assertThat(FinanceActions.fundActions(president, eventFund, true, false, true)).doesNotContain("SETTLE");
		assertThat(FinanceActions.fundActions(treasurer, eventFund, true, false, true)).endsWith("SETTLE");
		assertThat(FinanceActions.fundActions(treasurer, eventFund, true, false, false)).doesNotContain("SETTLE");
	}

	@Test
	void eventFundIsVisibleToBoardAndCrewOnly() {
		UUID eventId = UUID.randomUUID();
		Fund eventFund = FinanceFixtures.eventFund(eventId);
		Fund otherFund = FinanceFixtures.eventFund(UUID.randomUUID());
		FinanceViewer president = FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.president());
		FinanceViewer lead = FinanceFixtures.eventLead(UUID.randomUUID(), eventId);
		FinanceViewer staff = FinanceFixtures.outsider(proposerId, eventId);
		FinanceViewer member = FinanceFixtures.viewer(UUID.randomUUID(), Set.of());
		FinanceTransaction income = FinanceFixtures.income(eventFund, UUID.randomUUID(), 10_000);
		FinanceTransaction proposal = FinanceFixtures.proposal(eventFund, proposerId, 50_000);

		assertThat(president.canViewFund(eventFund)).isTrue();
		assertThat(lead.canViewFund(eventFund)).isTrue();
		assertThat(lead.canViewFund(otherFund)).isFalse();
		assertThat(lead.canViewFund(fund)).isTrue();
		assertThat(staff.canViewFund(eventFund)).isTrue();
		assertThat(staff.canViewFund(fund)).isFalse();
		assertThat(member.canViewFund(eventFund)).isFalse();
		assertThat(member.canViewTransaction(income, eventFund, null)).isFalse();
		assertThat(member.canViewTransaction(income, eventFund, fund)).isTrue();
		assertThat(staff.canViewTransaction(income, eventFund, null)).isTrue();
		assertThat(staff.canViewTransaction(proposal, eventFund, null)).isFalse();
		assertThat(lead.canViewTransaction(proposal, eventFund, null)).isTrue();
		assertThat(lead.canViewTransaction(FinanceFixtures.proposal(fund, proposerId, 50_000), fund, null)).isFalse();
	}

	@Test
	void dissolvedClubKeepsOnlyViewActions() {
		FinanceViewer treasurer = FinanceFixtures.dissolvedViewer(UUID.randomUUID(), FinanceFixtures.treasurer());
		FinanceTransaction approved = FinanceFixtures.proposal(fund, proposerId, 50_000);
		approved.approve(UUID.randomUUID(), NOW);
		FinanceTransaction proposal = FinanceFixtures.proposal(fund, proposerId, 50_000);
		FinanceTransaction income = FinanceFixtures.income(fund, UUID.randomUUID(), 10_000);

		assertThat(FinanceActions.fundActions(treasurer, fund, true, false, true))
			.containsExactly("VIEW_REQUESTS", "VIEW_ADVANCES");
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
