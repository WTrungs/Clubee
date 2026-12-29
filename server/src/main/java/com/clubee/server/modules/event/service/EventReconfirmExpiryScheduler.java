package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventReconfirmExpiryScheduler {

	private final EventRepository eventRepository;

	private final EventRegistrationRepository registrationRepository;

	private final EventRegistrationService registrationService;

	private final TransactionTemplate transactionTemplate;

	private final Clock clock;

	@Scheduled(fixedDelayString = "${clubee.event.reconfirm-sweep-ms:60000}")
	public void expirePendingReconfirmations() {
		Instant now = Instant.now(clock);
		List<UUID> eventIds = registrationRepository.findExpiredReconfirmEventIds(now);
		for (UUID eventId : eventIds) {
			try {
				transactionTemplate.executeWithoutResult(status -> expireForEvent(eventId, now));
			}
			catch (RuntimeException ex) {
				log.warn("Reconfirm expiry sweep failed for event {}: {}", eventId, ex.getClass().getName());
			}
		}
	}

	private void expireForEvent(UUID eventId, Instant now) {
		Event event = eventRepository.findByIdForUpdate(eventId).orElse(null);
		if (event == null || event.effectiveStatus(now).isLocked()) {
			return;
		}
		boolean beforeStart = now.isBefore(event.getStartAt());
		List<EventRegistration> expired = registrationRepository.findExpiredReconfirmByEventId(eventId, now);
		for (EventRegistration reg : expired) {
			registrationService.expireReconfirmation(event, reg, now);
			if (beforeStart) {
				registrationService.promoteNextWaitlisted(event, now);
			}
		}
	}

}
