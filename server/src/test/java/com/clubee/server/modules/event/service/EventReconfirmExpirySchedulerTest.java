package com.clubee.server.modules.event.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class EventReconfirmExpirySchedulerTest {

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	@Mock
	private EventRepository eventRepository;

	@Mock
	private EventRegistrationRepository registrationRepository;

	@Mock
	private EventRegistrationService registrationService;

	@Mock
	private TransactionTemplate transactionTemplate;

	@Mock
	private EventRegistration brokenSeat;

	@Mock
	private EventRegistration expiredSeat;

	@Test
	void oneFailingEventDoesNotStopTheOthers() {
		Event broken = event();
		Event next = event();
		doAnswer(call -> {
			call.<Consumer<TransactionStatus>>getArgument(0).accept(null);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
		when(registrationRepository.findExpiredReconfirmEventIds(NOW))
			.thenReturn(List.of(broken.getId(), next.getId()));
		when(eventRepository.findByIdForUpdate(broken.getId())).thenReturn(Optional.of(broken));
		when(eventRepository.findByIdForUpdate(next.getId())).thenReturn(Optional.of(next));
		when(registrationRepository.findExpiredReconfirmByEventId(broken.getId(), NOW)).thenReturn(List.of(brokenSeat));
		when(registrationRepository.findExpiredReconfirmByEventId(next.getId(), NOW)).thenReturn(List.of(expiredSeat));
		doThrow(new IllegalStateException("down")).when(registrationService)
			.expireReconfirmation(broken, brokenSeat, NOW);

		new EventReconfirmExpiryScheduler(eventRepository, registrationRepository, registrationService,
			transactionTemplate, Clock.fixed(NOW, ClockConfig.ZONE)).expirePendingReconfirmations();

		verify(registrationService).expireReconfirmation(next, expiredSeat, NOW);
		verify(registrationService).promoteNextWaitlisted(next, NOW);
	}

	private static Event event() {
		UUID leadId = UUID.randomUUID();
		Event event = Event.create(UUID.randomUUID(), "CLB Guitar", "Đêm nhạc", "", NOW.plus(Duration.ofDays(3)),
			NOW.plus(Duration.ofDays(4)), EventFormat.OFFLINE, "Hội trường", null, 10, null, false, false,
			EventStatus.REGISTRATION_OPEN, leadId, leadId, leadId);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

}
