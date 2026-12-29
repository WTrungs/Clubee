package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventProgram;
import com.clubee.server.modules.event.api.EventProgramQuery;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventActivityRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventProgramQueryService implements EventProgramQuery {

	private static final Set<EventStatus> RUNNABLE = Set.of(
		EventStatus.APPROVED, EventStatus.REGISTRATION_OPEN, EventStatus.ONGOING);

	private final EventActivityRepository repository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<EventProgram> approvedPrograms(UUID clubId) {
		Instant now = Instant.now(clock);
		return repository.findUnfinished(clubId, now).stream()
			.filter(event -> RUNNABLE.contains(event.effectiveStatus(now)))
			.map(event -> new EventProgram(event.getId(), event.getName(), event.getStartAt(), event.getEndAt()))
			.toList();
	}

}
