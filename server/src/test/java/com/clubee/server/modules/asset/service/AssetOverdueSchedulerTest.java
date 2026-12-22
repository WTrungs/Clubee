package com.clubee.server.modules.asset.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AssetOverdueSchedulerTest {

	private static final Instant NOW = Instant.parse("2026-11-10T18:00:00Z");

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);

	@Mock
	private AssetLoanRepository loanRepository;

	@Mock
	private AssetNotices notices;

	@Mock
	private TransactionTemplate transactionTemplate;

	private AssetOverdueScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new AssetOverdueScheduler(loanRepository, notices, transactionTemplate,
			Clock.fixed(NOW, ClockConfig.ZONE));
		doAnswer(call -> {
			call.<Consumer<TransactionStatus>>getArgument(0).accept(null);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
	}

	@Test
	void reportsOnlyLoansItManagedToMark() {
		AssetLoan mine = loan();
		AssetLoan markedElsewhere = loan();
		when(loanRepository.findOverdueNotNotified(TODAY)).thenReturn(List.of(mine, markedElsewhere));
		when(loanRepository.markOverdueNotified(mine.getId(), TODAY, NOW)).thenReturn(1);
		when(loanRepository.markOverdueNotified(markedElsewhere.getId(), TODAY, NOW)).thenReturn(0);

		scheduler.sweep();

		verify(notices).overdue(mine);
		verifyNoMoreInteractions(notices);
	}

	@Test
	void oneFailingLoanDoesNotStopTheOthers() {
		AssetLoan broken = loan();
		AssetLoan next = loan();
		when(loanRepository.findOverdueNotNotified(TODAY)).thenReturn(List.of(broken, next));
		when(loanRepository.markOverdueNotified(any(), any(), any())).thenReturn(1);
		doThrow(new IllegalStateException("down")).when(notices).overdue(broken);

		scheduler.sweep();

		verify(notices).overdue(next);
	}

	private static AssetLoan loan() {
		AssetLoan loan = AssetLoan.request(UUID.randomUUID(), UUID.randomUUID(), "Micro", UUID.randomUUID(), "Lan", 1,
			"Tập", TODAY.minusDays(3), TODAY.minusDays(1), NOW);
		ReflectionTestUtils.setField(loan, "id", UUID.randomUUID());
		return loan;
	}

}
