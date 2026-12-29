package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.finance.entity.DuesCampaign;
import com.clubee.server.modules.finance.entity.DuesItem;
import com.clubee.server.modules.finance.repository.DuesCampaignRepository;
import com.clubee.server.modules.finance.repository.DuesItemRepository;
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
public class DuesReminderScheduler {

	static final int REMIND_DAYS = 3;

	private final DuesCampaignRepository campaignRepository;

	private final DuesItemRepository itemRepository;

	private final ReminderAudience audience;

	private final FinanceNotices notices;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	@Scheduled(fixedDelayString = "${clubee.finance.deadline-sweep-ms:60000}")
	public void sweep() {
		LocalDate today = LocalDate.now(clock);
		LocalDate lastDay = today.plusDays(REMIND_DAYS);
		each(itemRepository.findNotRemindedSoon(today, lastDay), item -> remindSoon(item, today, lastDay));
		each(itemRepository.findNotRemindedOverdue(today), item -> remindOverdue(item, today));
	}

	private void remindSoon(DuesItem candidate, LocalDate today, LocalDate lastDay) {
		DuesCampaign campaign = lockOpenCampaign(candidate);
		if (campaign == null || campaign.getDueOn().isBefore(today) || campaign.getDueOn().isAfter(lastDay)) {
			return;
		}
		DuesItem item = owing(candidate);
		if (item != null && itemRepository.markRemindedSoon(item.getId(), clock.instant()) == 1 && reachable(item)) {
			notices.duesDueSoon(campaign, item);
		}
	}

	private void remindOverdue(DuesItem candidate, LocalDate today) {
		DuesCampaign campaign = lockOpenCampaign(candidate);
		if (campaign == null || !campaign.getDueOn().isBefore(today)) {
			return;
		}
		DuesItem item = owing(candidate);
		if (item != null && itemRepository.markRemindedOverdue(item.getId(), clock.instant()) == 1
				&& reachable(item)) {
			notices.duesOverdue(campaign, item);
		}
	}

	private DuesCampaign lockOpenCampaign(DuesItem candidate) {
		return campaignRepository.lockByIdAndClubId(candidate.getCampaignId(), candidate.getClubId())
			.filter(DuesCampaign::isOpen)
			.orElse(null);
	}

	private DuesItem owing(DuesItem candidate) {
		return itemRepository.findByIdAndCampaignId(candidate.getId(), candidate.getCampaignId())
			.filter(item -> item.owed() > 0)
			.orElse(null);
	}

	private boolean reachable(DuesItem item) {
		return audience.clubIsRunning(item.getClubId())
			&& audience.stillInClub(item.getClubId(), item.getAccountId());
	}

	private void each(List<DuesItem> items, Consumer<DuesItem> step) {
		for (DuesItem item : items) {
			try {
				transactionTemplate.executeWithoutResult(status -> step.accept(item));
			}
			catch (RuntimeException ex) {
				log.warn("Dues reminder sweep failed for item {}: {}", item.getId(), ex.getClass().getName());
			}
		}
	}

}
