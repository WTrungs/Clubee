package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermExtended;
import com.clubee.server.modules.term.api.TermExtensionContext;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import com.clubee.server.modules.term.dto.ExtendTermRequest;
import com.clubee.server.modules.term.dto.TermDetailResponse;
import com.clubee.server.modules.term.dto.TermExtensionResponse;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.entity.TermExtension;
import com.clubee.server.modules.term.repository.TermExtensionRepository;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TermExtensionService {
	private final TermRepository terms;
	private final TermExtensionRepository extensions;
	private final MembershipQuery memberships;
	private final ObjectProvider<TermExtensionContext> context;
	private final AccountDirectory accounts;
	private final ClubMutationLock locks;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public TermDetailResponse detail(UUID clubId, UUID termId, UUID viewerId) {
		requireMember(clubId, viewerId);
		Term term = find(clubId, termId);
		if (term.getStatus() != TermStatus.RUNNING && term.getStatus() != TermStatus.HANDING_OVER) throw new BusinessException(ErrorCode.TERM_DETAILS_UNAVAILABLE);
		return response(term, viewerId);
	}

	@Transactional
	public TermDetailResponse extend(UUID clubId, UUID termId, UUID actorId, ExtendTermRequest request) {
		locks.acquire(clubId);
		requireMember(clubId, actorId);
		Term term = find(clubId, termId);
		if (!context.getObject().canExtend(clubId, actorId)) throw new BusinessException(ErrorCode.FORBIDDEN);
		if (!Objects.equals(request.version(), term.getVersion())) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		if (term.getStatus() != TermStatus.RUNNING) throw new BusinessException(ErrorCode.TERM_NOT_RUNNING);
		LocalDate endOn = validate(term, request);
		LocalDate oldEnd = term.getEndOn();
		var moved = context.getObject().extend(view(term), endOn);
		var actor = person(actorId);
		term.extend(endOn);
		terms.saveAndFlush(term);
		extensions.saveAndFlush(TermExtension.recorded(termId, oldEnd, endOn, request.reason(), actor,
			Instant.now(clock).truncatedTo(ChronoUnit.MICROS), moved.stream().map(TermExtensionContext.MovedPosition::id).toList()));
		events.publishEvent(new TermExtended(clubId, termId, term.getName(), actorId, oldEnd, endOn, request.reason(), moved));
		terms.flush();
		return response(term, actorId);
	}

	private LocalDate validate(Term term, ExtendTermRequest request) {
		var error = new BusinessException(ErrorCode.VALIDATION);
		LocalDate end = null;
		try {
			if (request.endOn() != null && request.endOn().matches("\\d{4}-\\d{2}-\\d{2}")) end = LocalDate.parse(request.endOn());
		} catch (DateTimeParseException ignored) {
			end = null;
		}
		if (end == null) error.withFieldError("endOn", "validation.term.endOn");
		else if (!end.isAfter(term.getEndOn())) error.withFieldError("endOn", "validation.term.extension.afterCurrent");
		else if (!end.isAfter(LocalDate.now(clock))) error.withFieldError("endOn", "validation.term.endOn.future");
		else if (ChronoUnit.DAYS.between(term.getEndOn(), end) > 365) error.withFieldError("endOn", "validation.term.extension.maxDays");
		if (request.reason() == null || request.reason().length() < 5 || request.reason().length() > 500) {
			error.withFieldError("reason", "validation.term.extension.reason");
		}
		if (!error.getFieldErrorKeys().isEmpty()) throw error;
		return end;
	}

	private TermDetailResponse response(Term term, UUID viewerId) {
		boolean allowed = term.getStatus() == TermStatus.RUNNING && context.getObject().canExtend(term.getClubId(), viewerId);
		return new TermDetailResponse(term.getId(), term.getName(), term.getStartOn(), term.getEndOn(), term.getStatus(),
			term.getCreatedAt(), person(term.getCreatedBy()), null, null, null, null,
			extensions.findByTermIdOrderByToEndOnAsc(term.getId()).stream().map(TermExtensionResponse::from).toList(),
			allowed ? context.getObject().count(view(term)) : null, allowed ? List.of("EXTEND") : List.of(), term.getVersion());
	}

	private PersonName person(UUID id) {
		return accounts.namesOf(List.of(id)).getOrDefault(id, new PersonName(id, "Không xác định tên tại thời điểm ghi nhận"));
	}

	private void requireMember(UUID clubId, UUID id) {
		memberships.findCurrent(clubId, id).filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	private Term find(UUID clubId, UUID termId) {
		return terms.findByIdAndClubId(termId, clubId).orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND));
	}

	private static TermView view(Term term) {
		return new TermView(term.getId(), term.getClubId(), term.getName(), term.getStartOn(), term.getEndOn(), term.getStatus());
	}
}
