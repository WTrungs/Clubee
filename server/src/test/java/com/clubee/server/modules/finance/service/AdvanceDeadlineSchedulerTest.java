package com.clubee.server.modules.finance.service;

import static com.clubee.server.modules.finance.service.FinanceFixtures.CLUB_ID;
import static com.clubee.server.modules.finance.service.FinanceFixtures.NOW;
import static com.clubee.server.modules.finance.service.FinanceFixtures.TODAY;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdvanceDeadlineSchedulerTest {

	private static final LocalDate LAST_DAY = TODAY.plusDays(2);

	@Mock
	private AdvanceRepository advanceRepository;

	@Mock
	private ReminderAudience audience;

	@Mock
	private FinanceNotices notices;

	@Mock
	private TransactionTemplate transactionTemplate;

	private AdvanceDeadlineScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new AdvanceDeadlineScheduler(advanceRepository, audience, notices, transactionTemplate,
			Clock.fixed(NOW, ClockConfig.ZONE));
		doAnswer(call -> {
			call.<Consumer<TransactionStatus>>getArgument(0).accept(null);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
		when(audience.clubIsRunning(CLUB_ID)).thenReturn(true);
		when(audience.stillInClub(any(), any())).thenReturn(true);
	}

	@Test
	void announcesOnlyAdvancesItManagedToMark() {
		Advance mine = advance();
		Advance markedElsewhere = advance();
		givenDueSoon(mine, markedElsewhere);
		givenOverdue(mine, markedElsewhere);
		when(advanceRepository.markReminded(markedElsewhere.getId(), AdvanceStatus.HELD, TODAY, LAST_DAY, NOW))
			.thenReturn(0);
		when(advanceRepository.markOverdueNotified(markedElsewhere.getId(), AdvanceStatus.HELD, TODAY, NOW))
			.thenReturn(0);

		scheduler.sweep();

		verify(notices).advanceDueSoon(mine);
		verify(notices).advanceOverdue(mine, true);
		verifyNoMoreInteractions(notices);
	}

	@Test
	void oneFailingAdvanceDoesNotStopTheOthers() {
		Advance broken = advance();
		Advance next = advance();
		givenDueSoon(broken, next);
		givenOverdue(broken, next);
		doThrow(new IllegalStateException("down")).when(notices).advanceDueSoon(broken);
		doThrow(new IllegalStateException("down")).when(notices).advanceOverdue(broken, true);

		scheduler.sweep();

		verify(notices).advanceDueSoon(next);
		verify(notices).advanceOverdue(next, true);
	}

	@Test
	void dissolvedClubIsMarkedInSilence() {
		Advance advance = advance();
		givenDueSoon(advance);
		givenOverdue(advance);
		when(audience.clubIsRunning(CLUB_ID)).thenReturn(false);

		scheduler.sweep();

		verify(advanceRepository).markReminded(advance.getId(), AdvanceStatus.HELD, TODAY, LAST_DAY, NOW);
		verify(advanceRepository).markOverdueNotified(advance.getId(), AdvanceStatus.HELD, TODAY, NOW);
		verifyNoInteractions(notices);
	}

	@Test
	void requesterWhoLeftIsNotRemindedButLedgerKeepersStillHearAboutIt() {
		Advance advance = advance();
		givenDueSoon(advance);
		givenOverdue(advance);
		when(audience.stillInClub(CLUB_ID, advance.getRequesterId())).thenReturn(false);

		scheduler.sweep();

		verify(notices).advanceOverdue(advance, false);
		verifyNoMoreInteractions(notices);
	}

	private void givenDueSoon(Advance... advances) {
		when(advanceRepository.findNotReminded(AdvanceStatus.HELD, TODAY, LAST_DAY)).thenReturn(List.of(advances));
		when(advanceRepository.markReminded(any(), any(), any(), any(), any())).thenReturn(1);
	}

	private void givenOverdue(Advance... advances) {
		when(advanceRepository.findOverdueNotNotified(AdvanceStatus.HELD, TODAY)).thenReturn(List.of(advances));
		when(advanceRepository.markOverdueNotified(any(), any(), any(), any())).thenReturn(1);
	}

	private static Advance advance() {
		return FinanceFixtures.advance(FinanceFixtures.generalFund(), UUID.randomUUID(), 200_000);
	}

}
