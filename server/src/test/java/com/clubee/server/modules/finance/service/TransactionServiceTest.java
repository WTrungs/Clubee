package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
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
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.finance.dto.CreateTransactionRequest;
import com.clubee.server.modules.finance.dto.TransactionSummaryResponse;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.FinanceTransaction;
import com.clubee.server.modules.finance.entity.Fund;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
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
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransactionServiceTest {

	private final UUID treasurerId = UUID.randomUUID();

	private final UUID cancelledEventId = UUID.randomUUID();

	private final UUID runningEventId = UUID.randomUUID();

	private final Fund fund = FinanceFixtures.generalFund();

	private final Fund cancelledEventFund = FinanceFixtures.eventFund(cancelledEventId);

	private final Fund runningEventFund = FinanceFixtures.eventFund(runningEventId);

	@Mock
	private FinanceGate gate;

	@Mock
	private GeneralFunds generalFunds;

	@Mock
	private FundRepository fundRepository;

	@Mock
	private FinanceTransactionRepository transactionRepository;

	@Mock
	private Vouchers vouchers;

	@Mock
	private FinanceViews views;

	@Mock
	private AccountDirectory accountDirectory;

	private TransactionService service;

	@Mock
	private FinanceAudit financeAudit;

	@Mock
	private FinanceNotices notices;

	@BeforeEach
	void setUp() {
		service = new TransactionService(gate, generalFunds, fundRepository, transactionRepository, vouchers, views,
			accountDirectory, financeAudit, notices,
			FinanceFixtures.fundEvents(FinanceFixtures.event(cancelledEventId, "Đêm nhạc", "CANCELLED"),
				FinanceFixtures.event(runningEventId, "Workshop", "ONGOING")),
			Clock.fixed(NOW, ClockConfig.ZONE));
		for (Fund eventFund : List.of(cancelledEventFund, runningEventFund)) {
			when(fundRepository.lockByIdAndClubId(eventFund.getId(), CLUB_ID)).thenReturn(Optional.of(eventFund));
		}
		when(generalFunds.ensure(CLUB_ID)).thenReturn(fund);
		when(fundRepository.findByIdAndClubId(fund.getId(), CLUB_ID)).thenReturn(Optional.of(fund));
		when(vouchers.resolve(any(), any(), anyInt(), anyString(), any())).thenReturn(List.of());
		when(transactionRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void treasurerRecordsIncomeStraightIntoLedger() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());

		service.create(CLUB_ID, treasurerId, income(150_000L, "SPONSORSHIP", "2026-12-17"));

		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getStatus()).isEqualTo(TransactionStatus.POSTED);
		assertThat(saved.getValue().getPosterId()).isEqualTo(treasurerId);
		assertThat(saved.getValue().getCategory()).isEqualTo(FinanceCategory.SPONSORSHIP);
		verify(financeAudit).created(saved.getValue(), fund, treasurerId);
	}

	@Test
	void memberCannotRecordIncome() {
		UUID memberId = UUID.randomUUID();
		givenViewer(memberId, Set.of());

		assertThatThrownBy(() -> service.create(CLUB_ID, memberId, income(150_000L, "SPONSORSHIP", "2026-12-17")))
			.isInstanceOf(BusinessException.class)
			.extracting(error -> ((BusinessException) error).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);
		verify(transactionRepository, never()).saveAndFlush(any());
	}

	@Test
	void incomeValidationReportsEveryBadField() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());

		assertThatThrownBy(() -> service.create(CLUB_ID, treasurerId, income(0L, "EQUIPMENT", "2026-12-19")))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
				assertThat(error.getFieldErrorKeys()).containsOnlyKeys("amount", "category", "occurredOn");
			});
	}

	@Test
	void departmentLeadProposesExpenseFromGeneralFund() {
		UUID leadId = UUID.randomUUID();
		givenViewer(FinanceFixtures.viewer(leadId, Set.of(), FinanceFixtures.departmentLead()));

		service.create(CLUB_ID, leadId, new CreateTransactionRequest(fund.getId().toString(), "EXPENSE", 80_000L,
			"PRINTING", "In poster", null, List.of(), null, null));

		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getStatus()).isEqualTo(TransactionStatus.PROPOSED);
		assertThat(saved.getValue().getProposerId()).isEqualTo(leadId);
		verify(notices).expenseProposed(saved.getValue(), fund, leadId);
	}

	@Test
	void eventLeadProposesExpenseFromTheirOwnFundOnly() {
		UUID leadId = UUID.randomUUID();
		givenViewer(FinanceFixtures.eventLead(leadId, runningEventId));

		service.create(CLUB_ID, leadId, expense(runningEventFund, "PRINTING", 80_000L));

		ArgumentCaptor<FinanceTransaction> saved = ArgumentCaptor.forClass(FinanceTransaction.class);
		verify(transactionRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getFundId()).isEqualTo(runningEventFund.getId());
		verify(notices).expenseProposed(saved.getValue(), runningEventFund, leadId);
		assertThat(refusalOf(leadId, expense(cancelledEventFund, "REFUND", 80_000L)).getDetailKey())
			.isEqualTo("error.finance.forbidden.proposeExpense");
		assertThat(refusalOf(leadId, expense(fund, "PRINTING", 80_000L)).getErrorCode())
			.isEqualTo(ErrorCode.FORBIDDEN);
	}

	@Test
	void departmentLeadIsToldThatEventFundsAreNotTheirs() {
		UUID departmentLeadId = UUID.randomUUID();
		givenViewer(FinanceFixtures.viewer(departmentLeadId, Set.of(), FinanceFixtures.departmentLead()));

		assertThat(refusalOf(departmentLeadId, expense(runningEventFund, "PRINTING", 80_000L)).getDetailKey())
			.isEqualTo("error.finance.forbidden.proposeEventExpense");
	}

	@Test
	void cancelledEventFundTakesOnlyRefundsAfterTheFieldChecks() {
		UUID presidentId = UUID.randomUUID();
		givenViewer(presidentId, FinanceFixtures.president());

		assertThat(refusalOf(presidentId, expense(cancelledEventFund, "PRINTING", 0L)).getErrorCode())
			.isEqualTo(ErrorCode.VALIDATION);
		assertThat(refusalOf(presidentId, expense(cancelledEventFund, "PRINTING", 80_000L)).getErrorCode())
			.isEqualTo(ErrorCode.EVENT_CANCELLED);
		verify(transactionRepository, never()).saveAndFlush(any());

		service.create(CLUB_ID, presidentId, expense(cancelledEventFund, "REFUND", 80_000L));
		verify(transactionRepository).saveAndFlush(any());
	}

	@Test
	void settledFundTakesNothing() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());
		cancelledEventFund.settle(treasurerId, NOW);

		assertThat(refusalOf(treasurerId, expense(cancelledEventFund, "REFUND", 80_000L)).getErrorCode())
			.isEqualTo(ErrorCode.FUND_SETTLED);
	}

	@Test
	void adjustmentNeedsPostedOriginalOfSameFund() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());
		FinanceTransaction pending = FinanceFixtures.proposal(fund, UUID.randomUUID(), 10_000);
		when(transactionRepository.findByIdAndClubId(pending.getId(), CLUB_ID)).thenReturn(Optional.of(pending));

		assertThatThrownBy(() -> service.create(CLUB_ID, treasurerId, new CreateTransactionRequest(
			fund.getId().toString(), "ADJUSTMENT", 5_000L, null, "Ghi nhầm số tiền", null, List.of(),
			pending.getId().toString(), "OUT")))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_ORIGINAL));
	}

	@Test
	void unknownFundAndTypeAreRejected() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());

		assertThatThrownBy(() -> service.create(CLUB_ID, treasurerId, new CreateTransactionRequest(
			UUID.randomUUID().toString(), "INCOME", 1L, "SPONSORSHIP", "Thu", "2026-12-01", List.of(), null, null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FUND_NOT_FOUND));
		assertThatThrownBy(() -> service.create(CLUB_ID, treasurerId, new CreateTransactionRequest(
			fund.getId().toString(), TransactionType.TRANSFER.name(), 1L, null, "Chuyển", null, List.of(), null,
			null)))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getFieldErrorKeys()).containsOnlyKeys("type"));
	}

	@Test
	void unknownStatusFilterGivesEmptyPageWithoutQuery() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());

		PageResponse<TransactionSummaryResponse> page = service.list(CLUB_ID, treasurerId,
			new TransactionFilter(null, List.of("NOPE"), null, null, null, null, null, false), 0, 20);

		assertThat(page.content()).isEmpty();
		assertThat(page.size()).isEqualTo(20);
		verify(transactionRepository, never()).findAll(any(Specification.class),
			any(Pageable.class));
	}

	@Test
	void emptyPageClampsRequestedSize() {
		givenViewer(treasurerId, FinanceFixtures.treasurer());

		PageResponse<TransactionSummaryResponse> page = service.list(CLUB_ID, treasurerId,
			new TransactionFilter(null, List.of("NOPE"), null, null, null, null, null, false), -3, 0);

		assertThat(page.page()).isZero();
		assertThat(page.size()).isEqualTo(1);
	}

	private CreateTransactionRequest income(Long amount, String category, String occurredOn) {
		return new CreateTransactionRequest(fund.getId().toString(), "INCOME", amount, category, "Tài trợ in áo",
			occurredOn, List.of(), null, null);
	}

	private static CreateTransactionRequest expense(Fund fund, String category, Long amount) {
		return new CreateTransactionRequest(fund.getId().toString(), "EXPENSE", amount, category, "In poster", null,
			List.of(), null, null);
	}

	private BusinessException refusalOf(UUID accountId, CreateTransactionRequest request) {
		return catchThrowableOfType(BusinessException.class, () -> service.create(CLUB_ID, accountId, request));
	}

	private void givenViewer(UUID accountId, Set<Permission> permissions) {
		givenViewer(FinanceFixtures.viewer(accountId, permissions));
	}

	private void givenViewer(FinanceViewer viewer) {
		when(gate.enter(eq(CLUB_ID), eq(viewer.accountId()))).thenReturn(viewer);
		when(gate.enterForWrite(eq(CLUB_ID), eq(viewer.accountId()))).thenReturn(viewer);
	}

}
