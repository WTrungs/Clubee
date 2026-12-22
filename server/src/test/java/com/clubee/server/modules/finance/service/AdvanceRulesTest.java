package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.Fund;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdvanceRulesTest {

	private final UUID requesterId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	private final FinanceViewer president = FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.president());

	private final FinanceViewer treasurer = FinanceFixtures.viewer(UUID.randomUUID(), FinanceFixtures.treasurer());

	private final FinanceViewer requester = FinanceFixtures.viewer(requesterId, Set.of(),
		FinanceFixtures.departmentLead());

	@Test
	void actionsFollowStatusAndRole() {
		Advance advance = FinanceFixtures.advance(fund, requesterId, 200_000);
		assertThat(AdvanceActions.of(president, advance, fund)).containsExactly("APPROVE", "REJECT");
		assertThat(AdvanceActions.of(requester, advance, fund)).isEmpty();

		advance.approve(president.accountId(), NOW);
		assertThat(AdvanceActions.of(treasurer, advance, fund)).containsExactly("DISBURSE");
		assertThat(AdvanceActions.of(president, advance, fund)).isEmpty();

		advance.disburse(treasurer.accountId(), TODAY, UUID.randomUUID());
		assertThat(AdvanceActions.of(requester, advance, fund)).containsExactly("SUBMIT_SETTLEMENT");
		assertThat(AdvanceActions.of(treasurer, advance, fund)).containsExactly("CLOSE");
		advance.lineSubmitted();
		assertThat(AdvanceActions.of(treasurer, advance, fund)).containsExactly("DECIDE_LINES");
		assertThat(AdvanceActions.needsAction(List.of("DECIDE_LINES"))).isTrue();
		assertThat(AdvanceActions.needsAction(List.of("CLOSE", "SUBMIT_SETTLEMENT"))).isFalse();
		assertThat(AdvanceActions.of(FinanceFixtures.dissolvedViewer(treasurer.accountId(),
			FinanceFixtures.treasurer()), advance, fund)).isEmpty();
	}

	@Test
	void overdueOnlyWhileMoneyIsHeld() {
		Advance advance = FinanceFixtures.advance(fund, requesterId, 200_000);
		LocalDate afterDeadline = advance.getSettleBy().plusDays(1);
		assertThat(advance.overdueOn(afterDeadline)).isFalse();

		advance.approve(president.accountId(), NOW);
		advance.disburse(treasurer.accountId(), TODAY, UUID.randomUUID());
		assertThat(advance.overdueOn(afterDeadline)).isTrue();
		assertThat(advance.overdueOn(advance.getSettleBy())).isFalse();
		assertThat(president.canViewAdvance(advance, fund)).isTrue();
		assertThat(requester.canViewAdvance(advance, fund)).isTrue();
		assertThat(FinanceFixtures.viewer(UUID.randomUUID(), Set.of()).canViewAdvance(advance, fund)).isFalse();
	}

}
