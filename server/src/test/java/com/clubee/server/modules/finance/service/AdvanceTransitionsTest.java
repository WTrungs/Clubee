package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.finance.dto.AdvanceTransitionRequest;
import com.clubee.server.modules.finance.dto.CloseAdvanceRequest;
import com.clubee.server.modules.finance.dto.PersonRefResponse;
import com.clubee.server.modules.finance.dto.SettlementLineDecisionRequest;
import com.clubee.server.modules.finance.dto.SubmitSettlementLineRequest;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceClosureKind;
import com.clubee.server.modules.finance.entity.AdvanceLine;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import com.clubee.server.modules.finance.repository.AdvanceLineRepository;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import com.clubee.server.modules.finance.repository.FinanceTransactionRepository;
import com.clubee.server.modules.finance.repository.FundRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdvanceTransitionsTest {

	private final UUID requesterId = UUID.randomUUID();

	private final UUID presidentId = UUID.randomUUID();

	private final UUID treasurerId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	@Mock
	private FinanceGate gate;

	@Mock
	private AdvanceService advanceService;

	@Mock
	private AdvanceRepository advanceRepository;

	@Mock
	private AdvanceLineRepository lineRepository;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private FinanceAttachmentRepository attachmentRepository;

	@Mock
	private Vouchers vouchers;

	@Mock
	private AdvanceViews advanceViews;

	@Mock
	private FinanceViews views;

	private AdvanceTransitions transitions;

	private Advance advance;

	@Mock
	private FinanceAudit financeAudit;

	@Mock
	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		transitions = new AdvanceTransitions(gate, advanceService, advanceRepository, lineRepository, fundRepository,
			transactionRepository, attachmentRepository, vouchers, advanceViews, views,
			FinanceFixtures.fundEvents(), financeAudit, notices, Clock.fixed(NOW, ClockConfig.ZONE));
		advance = FinanceFixtures.advance(fund, requesterId, 200_000);
		givenViewer(requesterId, FinanceFixtures.departmentLead());
		givenViewer(presidentId, FinanceFixtures.president());
		givenViewer(treasurerId, FinanceFixtures.treasurer());
		when(advanceService.visibleAdvance(any(), eq(advance.getId()))).thenReturn(advance);
		when(advanceRepository.findByIdAndClubId(advance.getId(), CLUB_ID)).thenReturn(Optional.of(advance));
		when(advanceRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));
		when(lineRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));
		when(views.person(requesterId)).thenReturn(new PersonRefResponse(requesterId, "Nguyễn An"));
		when(vouchers.resolve(any(), any(), anyInt(), anyString(), any())).thenReturn(List.of());
	}

	@Test
	void requesterCannotApproveOwnAdvanceAndLeadsCannotApprove() {
		ReflectionTestUtils.setField(advance, "requesterId", presidentId);

		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), presidentId, transition("APPROVE")))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.SELF_APPROVAL);
		UUID leadId = UUID.randomUUID();
		givenViewer(leadId, FinanceFixtures.departmentLead());
		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), leadId, transition("APPROVE")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.approveAdvance"));
	}

	@Test
	void staleVersionComesBeforeStateAndRejectNeedsReason() {
		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), presidentId,
			new AdvanceTransitionRequest("REJECT", 1L, null, null)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.VERSION_CONFLICT);
		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), presidentId,
			new AdvanceTransitionRequest("REJECT", 3L, "ngắn", null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("reason"));

		transitions.transition(CLUB_ID, advance.getId(), presidentId,
			new AdvanceTransitionRequest("APPROVE", 3L, null, null));
		assertThat(advance.getStatus()).isEqualTo(AdvanceStatus.APPROVED);
		assertThat(advance.getApproverId()).isEqualTo(presidentId);
		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), presidentId,
			new AdvanceTransitionRequest("APPROVE", 3L, null, null)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_TRANSITION);
	}

	@Test
	void disbursingChecksBalanceUnderLock() {
		advance.approve(presidentId, NOW);
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(150_000L);

		assertThatThrownBy(() -> transitions.transition(CLUB_ID, advance.getId(), treasurerId, transition("DISBURSE")))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_BALANCE);
				assertThat(error.getArgs()).containsExactly("Quỹ chung", "150.000 ₫", "200.000 ₫");
			});
		verify(fundRepository).lockById(fund.getId());
		verify(transactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void disbursementPostsExpenseApprovedByAdvanceApprover() {
		advance.approve(presidentId, NOW);
		when(transactionRepository.balanceOf(fund.getId())).thenReturn(500_000L);

		transitions.transition(CLUB_ID, advance.getId(), treasurerId,
			new AdvanceTransitionRequest("DISBURSE", 3L, null, "2026-12-17"));

		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		FinanceTransaction expense = saved.getValue();
		assertThat(expense.getType()).isEqualTo(TransactionType.EXPENSE);
		assertThat(expense.getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(expense.getAmount()).isEqualTo(200_000);
		assertThat(expense.getProposerId()).isEqualTo(requesterId);
		assertThat(expense.getApproverId()).isEqualTo(presidentId);
		assertThat(expense.getPosterId()).isEqualTo(treasurerId);
		assertThat(expense.getAdvanceId()).isEqualTo(advance.getId());
		assertThat(expense.getDescription()).isEqualTo("Tạm ứng: Mua dây đàn cho buổi tập (Nguyễn An)");
		assertThat(advance.getStatus()).isEqualTo(AdvanceStatus.DISBURSED);
		assertThat(advance.getDisbursementTxId()).isEqualTo(expense.getId());
		assertThat(advance.getDisbursedOn()).isEqualTo(TODAY.minusDays(1));
	}

	@Test
	void onlyRequesterSubmitsVouchersWhileHoldingMoney() {
		assertThatThrownBy(() -> transitions.submitLine(CLUB_ID, advance.getId(), treasurerId, line(3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.forbidden.submitSettlement"));
		assertThatThrownBy(() -> transitions.submitLine(CLUB_ID, advance.getId(), requesterId, line(3L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_TRANSITION);

		disburse();
		assertThatThrownBy(() -> transitions.submitLine(CLUB_ID, advance.getId(), requesterId,
			new SubmitSettlementLineRequest(0L, "ab", "2026-12-19", List.of(), 3L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getFieldErrorKeys())
				.containsOnlyKeys("amount", "description", "spentOn", "attachmentIds"));

		transitions.submitLine(CLUB_ID, advance.getId(), requesterId, line(3L));
		assertThat(advance.getPendingLines()).isEqualTo(1);
	}

	@Test
	void confirmingLineMovesToPartiallySettledAndReturnNeedsNote() {
		disburse();
		AdvanceLine line = givenLine(120_000);

		assertThatThrownBy(() -> transitions.decideLine(CLUB_ID, advance.getId(), line.getId(), treasurerId,
			new SettlementLineDecisionRequest("RETURN", "ít", 3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("note"));
		assertThatThrownBy(() -> transitions.decideLine(CLUB_ID, advance.getId(), line.getId(), presidentId,
			new SettlementLineDecisionRequest("CONFIRM", null, 3L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);

		transitions.decideLine(CLUB_ID, advance.getId(), line.getId(), treasurerId,
			new SettlementLineDecisionRequest("CONFIRM", null, 3L));
		assertThat(advance.getStatus()).isEqualTo(AdvanceStatus.PARTIALLY_SETTLED);
		assertThat(advance.getConfirmedAmount()).isEqualTo(120_000);
		assertThat(advance.getPendingLines()).isZero();
		assertThatThrownBy(() -> transitions.decideLine(CLUB_ID, advance.getId(), line.getId(), treasurerId,
			new SettlementLineDecisionRequest("CONFIRM", null, 3L)))
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.INVALID_TRANSITION);
	}

	@Test
	void closingWithPendingLinesIsRefused() {
		disburse();
		advance.lineSubmitted();
		advance.lineSubmitted();

		assertThatThrownBy(() -> transitions.close(CLUB_ID, advance.getId(), treasurerId,
			new CloseAdvanceRequest(null, 3L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ADVANCE_HAS_PENDING_LINES);
				assertThat(error.getArgs()).containsExactly("2");
			});
	}

	@Test
	void surplusIsRefundedAsPostedIncreaseOfFund() {
		FinanceTransaction disbursement = disburse();
		advance.lineSubmitted();
		advance.lineConfirmed(150_000);
		when(transactionRepository.findByIdAndClubId(disbursement.getId(), CLUB_ID))
			.thenReturn(Optional.of(disbursement));

		assertThatThrownBy(() -> transitions.close(CLUB_ID, advance.getId(), treasurerId,
			new CloseAdvanceRequest("2026-12-19", 3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("refundOn"));

		transitions.close(CLUB_ID, advance.getId(), treasurerId, new CloseAdvanceRequest(null, 3L));
		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		FinanceTransaction refund = saved.getValue();
		assertThat(refund.getType()).isEqualTo(TransactionType.ADJUSTMENT);
		assertThat(refund.getDirection()).isEqualTo(Flow.IN);
		assertThat(refund.getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(refund.getAmount()).isEqualTo(50_000);
		assertThat(refund.getOriginalId()).isEqualTo(disbursement.getId());
		assertThat(refund.getAdvanceId()).isEqualTo(advance.getId());
		assertThat(advance.getStatus()).isEqualTo(AdvanceStatus.SETTLED);
		assertThat(advance.getClosureKind()).isEqualTo(AdvanceClosureKind.REFUND);
		assertThat(advance.getClosureTxId()).isEqualTo(refund.getId());
	}

	@Test
	void shortfallBecomesProposedExpenseOfRequesterAndExactCloseAddsNothing() {
		disburse();
		advance.lineSubmitted();
		advance.lineConfirmed(260_000);
		when(lineRepository.findByAdvanceId(advance.getId())).thenReturn(List.of());

		transitions.close(CLUB_ID, advance.getId(), treasurerId, new CloseAdvanceRequest(null, 3L));
		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getStatus()).isEqualTo(TransactionStatus.PROPOSED);
		assertThat(saved.getValue().getType()).isEqualTo(TransactionType.EXPENSE);
		assertThat(saved.getValue().getAmount()).isEqualTo(60_000);
		assertThat(saved.getValue().getProposerId()).isEqualTo(requesterId);
		assertThat(advance.getClosureKind()).isEqualTo(AdvanceClosureKind.TOP_UP);

		Advance exact = FinanceFixtures.advance(fund, requesterId, 100_000);
		exact.approve(presidentId, NOW);
		exact.disburse(treasurerId, TODAY, UUID.randomUUID());
		exact.lineSubmitted();
		exact.lineConfirmed(100_000);
		when(advanceRepository.findByIdAndClubId(exact.getId(), CLUB_ID)).thenReturn(Optional.of(exact));
		transitions.close(CLUB_ID, exact.getId(), treasurerId, new CloseAdvanceRequest(null, 3L));
		assertThat(exact.getClosureKind()).isEqualTo(AdvanceClosureKind.EXACT);
		assertThat(exact.getClosureTxId()).isNull();
		assertThat(exact.getClosureAmount()).isZero();
	}

	@Test
	void topUpCarriesOnlyConfirmedVouchers() {
		disburse();
		AdvanceLine confirmed = givenLine(150_000);
		AdvanceLine returned = givenLine(80_000);
		confirmed.confirm(treasurerId, NOW);
		advance.lineConfirmed(150_000);
		returned.returnWith("Thiếu hóa đơn đỏ", treasurerId, NOW);
		advance.lineReturned();
		AdvanceLine more = givenLine(100_000);
		more.confirm(treasurerId, NOW);
		advance.lineConfirmed(100_000);
		FinanceAttachment voucher = FinanceAttachment.uploaded(UUID.randomUUID(), CLUB_ID, requesterId);
		voucher.attachToLine(confirmed.getId());
		when(lineRepository.findByAdvanceId(advance.getId())).thenReturn(List.of(confirmed, returned, more));
		when(attachmentRepository.findByAdvanceLineIdIn(List.of(confirmed.getId(), more.getId())))
			.thenReturn(List.of(voucher));

		transitions.close(CLUB_ID, advance.getId(), treasurerId, new CloseAdvanceRequest(null, 3L));

		verify(attachmentRepository).findByAdvanceLineIdIn(List.of(confirmed.getId(), more.getId()));
		assertThat(voucher.getTransactionId()).isEqualTo(advance.getClosureTxId());
		assertThat(advance.getClosureAmount()).isEqualTo(50_000);
	}

	@Test
	void confirmationCannotPushTopUpAboveLimit() {
		disburse();
		advance.lineSubmitted();
		advance.lineConfirmed(1_000_000_000);
		AdvanceLine line = givenLine(300_000);

		assertThatThrownBy(() -> transitions.decideLine(CLUB_ID, advance.getId(), line.getId(), treasurerId,
			new SettlementLineDecisionRequest("CONFIRM", null, 3L)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getDetailKey()).isEqualTo("error.finance.advance.topUpTooLarge"));
	}

	private FinanceTransaction disburse() {
		advance.approve(presidentId, NOW);
		FinanceTransaction disbursement = withId(FinanceTransaction.advanceDisbursement(fund, advance, "Tạm ứng",
			treasurerId, TODAY, NOW));
		advance.disburse(treasurerId, TODAY, disbursement.getId());
		return disbursement;
	}

	private AdvanceLine givenLine(long amount) {
		AdvanceLine line = withId(AdvanceLine.submit(advance, amount, "Mua dây đàn", TODAY, NOW));
		advance.lineSubmitted();
		when(lineRepository.findByIdAndAdvanceId(line.getId(), advance.getId())).thenReturn(Optional.of(line));
		return line;
	}

	private static SubmitSettlementLineRequest line(long version) {
		return new SubmitSettlementLineRequest(120_000L, "Mua dây đàn", "2026-12-18",
			List.of(UUID.randomUUID().toString()), version);
	}

	private static AdvanceTransitionRequest transition(String action) {
		return new AdvanceTransitionRequest(action, 3L, null, null);
	}

	private void givenViewer(UUID accountId, Set<Permission> permissions) {
		FinanceViewer viewer = FinanceFixtures.viewer(accountId, permissions);
		when(gate.enter(eq(CLUB_ID), eq(accountId))).thenReturn(viewer);
		when(gate.enterForWrite(eq(CLUB_ID), eq(accountId))).thenReturn(viewer);
	}

	private static <T> T withId(T entity) {
		if (ReflectionTestUtils.getField(entity, "id") == null) {
			ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
			ReflectionTestUtils.setField(entity, "createdAt", NOW);
		}
		return entity;
	}

}
