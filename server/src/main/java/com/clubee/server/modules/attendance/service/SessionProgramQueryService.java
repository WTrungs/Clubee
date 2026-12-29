package com.clubee.server.modules.attendance.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.attendance.api.SessionProgram;
import com.clubee.server.modules.attendance.api.SessionProgramQuery;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class SessionProgramQueryService implements SessionProgramQuery {

	private final SessionRepository repository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<SessionProgram> unfinishedPrograms(UUID clubId, LocalDate startingBy) {
		Instant startBefore = DayRange.of(startingBy, startingBy).end();
		return repository.findUnfinished(clubId, Instant.now(clock), startBefore).stream()
			.map(session -> new SessionProgram(
				session.getId(), session.getTitle(), session.getStartAt(), session.getEndAt()))
			.toList();
	}

}
