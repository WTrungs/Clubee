package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class AssetOverdueScheduler {

	private final AssetLoanRepository loanRepository;

	private final AssetNotices notices;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	@Scheduled(fixedDelayString = "${clubee.asset.overdue-sweep-ms:60000}")
	public void sweep() {
		LocalDate today = LocalDate.now(clock);
		for (AssetLoan loan : loanRepository.findOverdueNotNotified(today)) {
			try {
				transactionTemplate.executeWithoutResult(status -> report(loan, today));
			}
			catch (RuntimeException ex) {
				log.warn("Asset overdue sweep failed for loan {}: {}", loan.getId(), ex.getClass().getName());
			}
		}
	}

	private void report(AssetLoan loan, LocalDate today) {
		if (loanRepository.markOverdueNotified(loan.getId(), today, Instant.now(clock)) == 1) {
			notices.overdue(loan);
		}
	}

}
