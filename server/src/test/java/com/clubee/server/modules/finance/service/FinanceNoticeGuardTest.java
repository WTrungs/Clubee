package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.NotificationTargetType;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinanceNoticeGuardTest {

	private final UUID proposerId = UUID.randomUUID();

	private final UUID memberId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private FinanceGate gate;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private AdvanceRepository advanceRepository;

	private FinanceNoticeGuard guard;

	@BeforeEach
	void setUp() {
		guard = new FinanceNoticeGuard(gate, transactionRepository, fundRepository, advanceRepository);
	}

	@Test
	void guardsTransactionsAndAdvances() {
		assertThat(guard.types()).containsExactlyInAnyOrder(NotificationTargetType.FINANCE,
			NotificationTargetType.ADVANCE);
	}

	@Test
	void pendingTransactionIsHiddenFromMembersWithoutBoardView() {
		FinanceTransaction proposal = givenTransaction(FinanceFixtures.proposal(fund, proposerId, 50_000));
		when(gate.tryEnter(CLUB_ID, memberId))
			.thenReturn(Optional.of(FinanceFixtures.viewer(memberId, Set.of())));
		when(gate.tryEnter(CLUB_ID, proposerId))
			.thenReturn(Optional.of(FinanceFixtures.viewer(proposerId, Set.of())));

		NotificationTarget target = NotificationTarget.finance(CLUB_ID, proposal.getId());

		assertThat(guard.denialOf(memberId, target)).contains(FinanceNoticeGuard.TRANSACTION_HIDDEN);
		assertThat(guard.denialOf(proposerId, target)).isEmpty();
	}

	@Test
	void formerMemberCannotOpenFinanceNotices() {
		FinanceTransaction income = givenTransaction(FinanceFixtures.income(fund, proposerId, 300_000));
		when(gate.tryEnter(CLUB_ID, memberId)).thenReturn(Optional.empty());

		assertThat(guard.denialOf(memberId, NotificationTarget.finance(CLUB_ID, income.getId())))
			.contains(FinanceNoticeGuard.TRANSACTION_HIDDEN);
	}

	@Test
	void advanceIsVisibleOnlyToRequesterOrBoard() {
		Advance advance = FinanceFixtures.advance(fund, proposerId, 200_000);
		when(advanceRepository.findByIdAndClubId(advance.getId(), CLUB_ID)).thenReturn(Optional.of(advance));
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		when(gate.tryEnter(CLUB_ID, memberId))
			.thenReturn(Optional.of(FinanceFixtures.viewer(memberId, Set.of())));
		UUID presidentId = UUID.randomUUID();
		when(gate.tryEnter(CLUB_ID, presidentId))
			.thenReturn(Optional.of(FinanceFixtures.viewer(presidentId, FinanceFixtures.president())));

		NotificationTarget target = NotificationTarget.advance(CLUB_ID, advance.getId());

		assertThat(guard.denialOf(memberId, target)).contains(FinanceNoticeGuard.ADVANCE_HIDDEN);
		assertThat(guard.denialOf(presidentId, target)).isEmpty();
	}

	@Test
	void eventLeadOpensPendingItemsOfTheirOwnFund() {
		UUID eventId = UUID.randomUUID();
		Fund eventFund = FinanceFixtures.eventFund(eventId);
		FinanceTransaction proposal = FinanceFixtures.proposal(eventFund, proposerId, 50_000);
		Advance advance = FinanceFixtures.advance(eventFund, proposerId, 200_000);
		when(transactionRepository.findByIdAndClubId(proposal.getId(), CLUB_ID)).thenReturn(Optional.of(proposal));
		when(advanceRepository.findByIdAndClubId(advance.getId(), CLUB_ID)).thenReturn(Optional.of(advance));
		when(fundRepository.findByIdAndClubId(eventFund.getId(), CLUB_ID)).thenReturn(Optional.of(eventFund));
		when(gate.tryEnter(CLUB_ID, memberId))
			.thenReturn(Optional.of(FinanceFixtures.eventLead(memberId, eventId)))
			.thenReturn(Optional.of(FinanceFixtures.eventLead(memberId, eventId)))
			.thenReturn(Optional.of(FinanceFixtures.eventLead(memberId, UUID.randomUUID())));

		assertThat(guard.denialOf(memberId, NotificationTarget.finance(CLUB_ID, proposal.getId()))).isEmpty();
		assertThat(guard.denialOf(memberId, NotificationTarget.advance(CLUB_ID, advance.getId()))).isEmpty();
		assertThat(guard.denialOf(memberId, NotificationTarget.advance(CLUB_ID, advance.getId())))
			.contains(FinanceNoticeGuard.ADVANCE_HIDDEN);
	}

	@Test
	void missingTargetIsLeftToTheInbox() {
		UUID missing = UUID.randomUUID();

		assertThat(guard.denialOf(memberId, NotificationTarget.finance(CLUB_ID, missing))).isEmpty();
		assertThat(guard.denialOf(memberId, NotificationTarget.advance(CLUB_ID, missing))).isEmpty();
		verifyNoInteractions(gate);
	}

	private FinanceTransaction givenTransaction(FinanceTransaction transaction) {
		when(transactionRepository.findByIdAndClubId(transaction.getId(), CLUB_ID))
			.thenReturn(Optional.of(transaction));
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		return transaction;
	}

}
