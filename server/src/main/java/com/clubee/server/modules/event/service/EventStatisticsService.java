package com.clubee.server.modules.event.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.event.api.EventStatistics;
import com.clubee.server.modules.event.api.EventStatusCount;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventNameRow;
import com.clubee.server.modules.event.repository.EventStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventStatisticsService implements EventStatistics {

	private final EventStatisticsRepository repository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<EventStatusCount> statusCounts(UUID clubId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		Instant now = Instant.now(clock);
		Map<EventStatus, Long> counts = repository.findStartingIn(clubId, range.start(), range.end()).stream()
			.map(event -> event.effectiveStatus(now))
			.filter(status -> status != EventStatus.DRAFT)
			.collect(Collectors.groupingBy(status -> status, () -> new EnumMap<>(EventStatus.class),
				Collectors.counting()));
		return counts.entrySet().stream()
			.map(entry -> new EventStatusCount(entry.getKey().name(), entry.getValue()))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, String> namesOf(Collection<UUID> eventIds) {
		return eventIds.isEmpty() ? Map.of() : repository.findNames(eventIds).stream()
			.collect(Collectors.toMap(EventNameRow::id, EventNameRow::name));
	}

}
