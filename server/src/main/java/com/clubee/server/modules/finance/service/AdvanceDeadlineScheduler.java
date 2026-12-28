package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.entity.Advance;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdvanceDeadlineScheduler {

	static final int REMIND_DAYS = 2;

	private final AdvanceRepository advanceRepository;

	private final ReminderAudience audience;

	private final FinanceNotices notices;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	@Scheduled(fixedDelayString = "${clubee.finance.deadline-sweep-ms:60000}")
	public void sweep() {
		LocalDate today = LocalDate.now(clock);
		LocalDate lastDay = today.plusDays(REMIND_DAYS);
		each(advanceRepository.findNotReminded(AdvanceStatus.HELD, today, lastDay),
			advance -> remind(advance, today, lastDay));
		each(advanceRepository.findOverdueNotNotified(AdvanceStatus.HELD, today),
			advance -> reportOverdue(advance, today));
	}

	private void remind(Advance advance, LocalDate today, LocalDate lastDay) {
		int marked = advanceRepository.markReminded(advance.getId(), AdvanceStatus.HELD, today, lastDay,
			clock.instant());
		if (marked == 1 && audience.clubIsRunning(advance.getClubId()) && requesterStays(advance)) {
			notices.advanceDueSoon(advance);
		}
	}

	private void reportOverdue(Advance advance, LocalDate today) {
		int marked = advanceRepository.markOverdueNotified(advance.getId(), AdvanceStatus.HELD, today,
			clock.instant());
		if (marked == 1 && audience.clubIsRunning(advance.getClubId())) {
			notices.advanceOverdue(advance, requesterStays(advance));
		}
	}

	private boolean requesterStays(Advance advance) {
		return audience.stillInClub(advance.getClubId(), advance.getRequesterId());
	}

	private void each(List<Advance> advances, Consumer<Advance> step) {
		for (Advance advance : advances) {
			try {
				transactionTemplate.executeWithoutResult(status -> step.accept(advance));
			}
			catch (RuntimeException ex) {
				log.warn("Advance deadline sweep failed for advance {}: {}", advance.getId(), ex.getClass().getName());
			}
		}
	}

}
