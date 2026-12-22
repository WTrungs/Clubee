package com.clubee.server.modules.event.service;

import com.clubee.server.modules.club.api.OpenActivitySource;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenEvent;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import com.clubee.server.modules.event.repository.EventSeatCount;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class OpenEventSource implements OpenActivitySource {

	private static final List<EventRegistrationStatus> SEATED = Arrays.stream(EventRegistrationStatus.values())
		.filter(EventRegistrationStatus::holdsSeat)
		.toList();

	private final EventActivityRepository repository;

	private final Clock clock;

	@Override
	public OpenActivityType type() {
		return OpenActivityType.EVENT;
	}

	@Override
	@Transactional(readOnly = true)
	public List<OpenEvent> open(Collection<UUID> clubIds) {
		Instant now = Instant.now(clock);
		List<Event> events = repository.findAcceptingGuests(clubIds, now).stream()
			.filter(event -> event.isRegistrationOpen(now))
			.toList();
		Map<UUID, Long> taken = seatsTaken(events);
		return events.stream()
			.map(event -> toOpenEvent(event, taken.getOrDefault(event.getId(), 0L)))
			.toList();
	}

	private Map<UUID, Long> seatsTaken(List<Event> events) {
		List<UUID> limited = events.stream()
			.filter(event -> event.getCapacity() != null)
			.map(Event::getId)
			.toList();
		if (limited.isEmpty()) {
			return Map.of();
		}
		return repository.countSeats(limited, SEATED).stream()
			.collect(Collectors.toMap(EventSeatCount::eventId, EventSeatCount::taken));
	}

	private static OpenEvent toOpenEvent(Event event, long taken) {
		Integer capacity = event.getCapacity();
		Integer seatsLeft = capacity == null ? null : (int) Math.max(capacity - taken, 0);
		return new OpenEvent(event.getId(), event.getClubId(), event.getName(), event.getStartAt(), event.getEndAt(),
			event.getFormat().name(), event.getLocation(), capacity, seatsLeft, event.getRegistrationDeadline());
	}

}
