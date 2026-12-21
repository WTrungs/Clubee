package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubFinanceSettings;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.finance.dto.TransactionTransitionRequest;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransactionTransitionsTest {

	private final UUID proposerId = UUID.randomUUID();

	private final UUID presidentId = UUID.randomUUID();

	private final UUID treasurerId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private FinanceGate gate;

	@Mock
	private TransactionService transactionService;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private Vouchers vouchers;

	@Mock
	private FinanceViews views;

	@Mock
	private ClubQuery clubQuery;

	private TransactionTransitions transitions;

	@Mock
	private FinanceAudit financeAudit;

	@Mock
	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		transitions = new TransactionTransitions(gate, transactionService, fundRepository, transactionRepository,
			vouchers, views, clubQuery, financeAudit, notices, Clock.fixed(NOW, ClockConfig.ZONE));
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(vouchers.resolve(any(), any(), anyInt(), anyString(), any())).thenReturn(List.of());
		when(clubQuery.financeSettingsOf(CLUB_ID)).thenReturn(new ClubFinanceSettings(200_000, 14, "09-01", "02-01",
			null));
	}

	@Test
	void presidentCannotApproveOwnProposal() {
		FinanceTransaction proposal = given(FinanceFixtures.proposal(fund, presidentId, 50_000), presidentId,
			FinanceFixtures.president());

		assertError(() -> transitions.transition(CLUB_ID, proposal.getId(), presidentId, request("APPROVE", 3)),
			ErrorCode.SELF_APPROVAL);
	}

	@Test
	void permissionIsCheckedBeforeVersionAndVersionBeforeState() {
		FinanceTransaction proposal = given(FinanceFixtures.proposal(fund, proposerId, 50_000), treasurerId,
			Set.of());

		assertError(() -> transitions.transition(CLUB_ID, proposal.getId(), treasurerId, request("APPROVE", 1)),
			ErrorCode.FORBIDDEN);

		given(proposal, presidentId, FinanceFixtures.president());
		assertError(() -> transitions.transition(CLUB_ID, proposal.getId(), presidentId, request("APPROVE", 1)),
			ErrorCode.VERSION_CONFLICT);

		proposal.withdraw();
		assertError(() -> transitions.transition(CLUB_ID, proposal.getId(), presidentId, request("APPROVE", 3)),
			ErrorCode.INVALID_TRANSITION);
	}

	@Test
	void rejectNeedsReason() {
		FinanceTransaction proposal = given(FinanceFixtures.proposal(fund, proposerId, 50_000), presidentId,
			FinanceFixtures.president());

		assertThatThrownBy(() -> transitions.transition(CLUB_ID, proposal.getId(), presidentId,
			new TransactionTransitionRequest("REJECT", 3L, "ít", null, null, null, null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("reason"));
	}

	@Test
	void postingBeyondBalanceIsBlocked() {
		FinanceTransaction expense = approvedExpense(150_000);
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(100_000L);

		assertError(() -> transitions.transition(CLUB_ID, expense.getId(), treasurerId, request("POST", 3)),
			ErrorCode.INSUFFICIENT_FUNDS);
		verify(fundRepository).lockById(fund.getId());
		assertThat(expense.getStatus()).isEqualTo(TransactionStatus.APPROVED);
	}

	@Test
	void postingAboveThresholdNeedsReceipt() {
		FinanceTransaction expense = approvedExpense(250_000);
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(1_000_000L);

		assertThatThrownBy(() -> transitions.transition(CLUB_ID, expense.getId(), treasurerId, request("POST", 3)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("receiptIds"));
	}

	@Test
	void overspendIsRecordedAtApprovedAmountAndRestBecomesSupplement() {
		FinanceTransaction expense = approvedExpense(100_000);
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(1_000_000L);

		transitions.transition(CLUB_ID, expense.getId(), treasurerId,
			new TransactionTransitionRequest("POST", 3L, null, 130_000L, "2026-12-18", List.of(), "Mua thêm"));

		assertThat(expense.getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(expense.getAmount()).isEqualTo(100_000);
		assertThat(expense.getActualAmount()).isEqualTo(130_000);
		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository, times(2)).saveAndFlush(saved.capture());
		FinanceTransaction supplement = saved.getAllValues().getFirst();
		assertThat(supplement.getAmount()).isEqualTo(30_000);
		assertThat(supplement.getStatus()).isEqualTo(TransactionStatus.PROPOSED);
		assertThat(supplement.getProposerId()).isEqualTo(proposerId);
		assertThat(supplement.getSupplementOfId()).isEqualTo(expense.getId());
		verify(financeAudit).created(supplement, fund, treasurerId);
		verify(financeAudit).statusChanged(expense, fund, TransactionStatus.APPROVED, treasurerId, null);
		verify(notices).posted(expense, treasurerId);
		verify(notices).supplementProposed(expense, supplement, 30_000, treasurerId);
	}

	@Test
	void decreaseIsPostedOnApprovalWhenFundCovers() {
		FinanceTransaction income = FinanceFixtures.income(fund, treasurerId, 300_000);
		FinanceTransaction decrease = given(FinanceFixtures.decrease(fund, income, treasurerId, 20_000), presidentId,
			FinanceFixtures.president());
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(300_000L);

		transitions.transition(CLUB_ID, decrease.getId(), presidentId, request("APPROVE", 3));

		assertThat(decrease.getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(decrease.getApproverId()).isEqualTo(presidentId);
		assertThat(decrease.getPosterId()).isEqualTo(treasurerId);
		verify(financeAudit).statusChanged(decrease, fund, TransactionStatus.PROPOSED, presidentId, null);
		verify(notices).decreaseApproved(decrease, presidentId);
	}

	@Test
	void rejectionIsLoggedWithItsReason() {
		FinanceTransaction proposal = given(FinanceFixtures.proposal(fund, proposerId, 50_000), presidentId,
			FinanceFixtures.president());

		transitions.transition(CLUB_ID, proposal.getId(), presidentId,
			new TransactionTransitionRequest("REJECT", 3L, "  Thiếu báo giá  ", null, null, null, null));

		verify(financeAudit).statusChanged(proposal, fund, TransactionStatus.PROPOSED, presidentId, "Thiếu báo giá");
		verify(notices).rejected(proposal, presidentId, "Thiếu báo giá");
	}

	@Test
	void onlyProposerWithdraws() {
		FinanceTransaction proposal = given(FinanceFixtures.proposal(fund, proposerId, 50_000), presidentId,
			FinanceFixtures.president());

		assertError(() -> transitions.transition(CLUB_ID, proposal.getId(), presidentId, request("WITHDRAW", 3)),
			ErrorCode.FORBIDDEN);
		verify(transactionRepository, never()).saveAndFlush(any());
		verify(financeAudit, never()).statusChanged(any(), any(), any(), any(), any());
	}

	private FinanceTransaction approvedExpense(long amount) {
		FinanceTransaction expense = FinanceFixtures.proposal(fund, proposerId, amount);
		expense.approve(presidentId, NOW);
		when(vouchers.countReceipts(anyList())).thenReturn(0L);
		return given(expense, treasurerId, FinanceFixtures.treasurer());
	}

	private FinanceTransaction given(FinanceTransaction transaction, UUID accountId, Set<Permission> permissions) {
		FinanceViewer viewer = FinanceFixtures.viewer(accountId, permissions);
		when(gate.enterForWrite(CLUB_ID, accountId)).thenReturn(viewer);
		when(transactionService.visibleTransaction(viewer, transaction.getId())).thenReturn(transaction);
		return transaction;
	}

	private static TransactionTransitionRequest request(String action, long version) {
		return new TransactionTransitionRequest(action, version, null, null, null, null, null);
	}

	private static void assertError(Runnable call, ErrorCode code) {
		Consumer<BusinessException> check = error -> assertThat(error.getErrorCode()).isEqualTo(code);
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class, check);
	}

}
