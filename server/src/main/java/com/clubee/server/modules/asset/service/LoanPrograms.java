package com.clubee.server.modules.asset.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.attendance.api.SessionProgram;
import com.clubee.server.modules.attendance.api.SessionProgramQuery;
import com.clubee.server.modules.event.api.EventProgram;
import com.clubee.server.modules.event.api.EventProgramQuery;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class LoanPrograms {

	private static final int SESSION_WINDOW_DAYS = 60;

	private final EventProgramQuery eventPrograms;

	private final SessionProgramQuery sessionPrograms;

	private final Clock clock;

	List<LoanProgramOptionResponse> openIn(UUID clubId) {
		LocalDate startingBy = LocalDate.now(clock).plusDays(SESSION_WINDOW_DAYS);
		return Stream.concat(
				eventPrograms.approvedPrograms(clubId).stream().map(LoanPrograms::ofEvent),
				sessionPrograms.unfinishedPrograms(clubId, startingBy).stream().map(LoanPrograms::ofSession))
			.sorted(Comparator.comparing(LoanProgramOptionResponse::startOn)
				.thenComparing(LoanProgramOptionResponse::name, Collator.getInstance(Locale.of("vi"))))
			.toList();
	}

	Optional<LoanProgramOptionResponse> find(UUID clubId, String type, String programId) {
		return QueryParams.uuid(programId).flatMap(id -> openIn(clubId).stream()
			.filter(option -> option.type().name().equals(type) && option.id().equals(id))
			.findFirst());
	}

	private static LoanProgramOptionResponse ofEvent(EventProgram event) {
		return new LoanProgramOptionResponse(
			LoanProgramType.EVENT, event.id(), event.name(), DateText.dayOf(event.startAt()),
			DateText.dayOf(event.endAt()));
	}

	private static LoanProgramOptionResponse ofSession(SessionProgram session) {
		LocalDate startOn = DateText.dayOf(session.startAt());
		return new LoanProgramOptionResponse(
			LoanProgramType.SESSION,
			session.id(),
			session.title() + " ngày " + DateText.date(startOn),
			startOn,
			DateText.dayOf(session.endAt()));
	}

}
