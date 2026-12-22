package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import com.clubee.server.modules.event.repository.EventSeatCount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OpenEventSourceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-03-01T03:00:00Z");

	private static final List<UUID> CLUBS = List.of(CLUB_ID, UUID.randomUUID());

	@Mock
	private EventActivityRepository repository;

	private OpenEventSource source;

	@BeforeEach
	void setUp() {
		source = new OpenEventSource(repository, Clock.fixed(NOW, ClockConfig.ZONE));
	}

	@Test
	void seatsLeftComesFromOneCountForAllLimitedEvents() {
		Event limited = event(EventStatus.REGISTRATION_OPEN, 50, null);
		Event untouched = event(EventStatus.REGISTRATION_OPEN, 10, NOW.plusSeconds(60));
		Event overbooked = event(EventStatus.REGISTRATION_OPEN, 2, null);
		Event unlimited = event(EventStatus.REGISTRATION_OPEN, null, null);
		when(repository.findAcceptingGuests(CLUBS, NOW)).thenReturn(List.of(limited, untouched, overbooked, unlimited));
		when(repository.countSeats(List.of(limited.getId(), untouched.getId(), overbooked.getId()),
			List.of(EventRegistrationStatus.CONFIRMED, EventRegistrationStatus.RECONFIRM_PENDING)))
			.thenReturn(List.of(new EventSeatCount(limited.getId(), 12), new EventSeatCount(overbooked.getId(), 3)));

		List<OpenEvent> open = source.open(CLUBS);

		assertThat(source.type()).isEqualTo(OpenActivityType.EVENT);
		assertThat(open).extracting(OpenEvent::seatsLeft).containsExactly(38, 10, 0, null);
		assertThat(open).extracting(OpenEvent::capacity).containsExactly(50, 10, 2, null);
		OpenEvent first = open.getFirst();
		assertThat(first.id()).isEqualTo(limited.getId());
		assertThat(first.clubId()).isEqualTo(CLUB_ID);
		assertThat(first.format()).isEqualTo("OFFLINE");
		assertThat(first.location()).isEqualTo("Phòng A");
		assertThat(first.deadline()).isEqualTo(limited.getStartAt());
		assertThat(open.get(1).deadline()).isEqualTo(NOW.plusSeconds(60));
	}

	@Test
	void unlimitedEventsNeedNoSeatCount() {
		when(repository.findAcceptingGuests(CLUBS, NOW))
			.thenReturn(List.of(event(EventStatus.REGISTRATION_OPEN, null, null)));

		assertThat(source.open(CLUBS)).hasSize(1);
		verify(repository, never()).countSeats(any(), any());
	}

	@Test
	void eventsThatStoppedTakingGuestsAreDropped() {
		when(repository.findAcceptingGuests(CLUBS, NOW)).thenReturn(List.of(event(EventStatus.APPROVED, null, null),
			event(EventStatus.REGISTRATION_OPEN, null, NOW)));

		assertThat(source.open(CLUBS)).isEmpty();
	}

	private static Event event(EventStatus status, Integer capacity, Instant deadline) {
		UUID leadId = UUID.randomUUID();
		Instant startAt = NOW.plus(Duration.ofDays(3));
		Event event = Event.create(CLUB_ID, "Tên cũ", "Workshop", "Nội dung", startAt,
			startAt.plus(Duration.ofHours(2)), EventFormat.OFFLINE, "Phòng A", null, capacity, deadline, true, false,
			status, leadId, leadId, leadId);
		ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
		return event;
	}

}
