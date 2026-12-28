package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.dto.PersonnelChangeListResponse;
import com.clubee.server.modules.org.dto.PersonnelChangeResponse;
import com.clubee.server.modules.org.dto.PositionAuditSnapshot;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.api.AuditHistoryQuery;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class PersonnelHistoryService {
	private static final Comparator<PersonnelChangeResponse> NEWEST_FIRST = Comparator
		.comparing(PersonnelChangeResponse::at).thenComparing(PersonnelChangeResponse::id).reversed();
	private final OrgMutationAccess access;
	private final AuditHistoryQuery history;
	private final MembershipChangeFeed memberships;
	private final TermApi terms;
	private final JsonMapper json;

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public PersonnelChangeListResponse list(UUID clubId, UUID actorId, UUID termId, String kind, UUID userId, LocalDate from, LocalDate to, int page, int size) {
		access.read(clubId, actorId, "ORG-03");
		if (kind != null && !Set.of("GRANT_ROLE", "REVOKE_ROLE", "ROLE_EXPIRED", "JOIN", "CONFIRM", "ON_LEAVE", "RETURN", "RESIGN", "REMOVED", "TRANSFER").contains(kind)
				|| from != null && to != null && from.isAfter(to)) throw new BusinessException(ErrorCode.VALIDATION);
		var term = termId == null ? terms.findCurrent(clubId).orElse(null) : terms.findById(clubId, termId).orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND));
		if (term != null && term.status() == TermStatus.PREPARING) throw new BusinessException(ErrorCode.VALIDATION);
		var positions = history.positionsIn(clubId).stream().map(entry -> {
			var snapshot = json.readValue(entry.afterValue(), PositionAuditSnapshot.class);
			var before = entry.beforeValue() == null ? null : json.readValue(entry.beforeValue(), PositionResponse.class);
			return new PersonnelChangeResponse(entry.id(), entry.at(), snapshot.effectiveOn(), snapshot.kind(), before == null ? snapshot.position().holder() : before.holder(),
				label(before), "GRANT_ROLE".equals(snapshot.kind()) ? label(snapshot.position()) : null, snapshot.actor(), entry.reason());
		});
		var entries = Stream.concat(positions, memberships.of(clubId).stream())
			.filter(entry -> term != null && !entry.effectiveOn().isBefore(term.startOn())
				&& (term.status() != TermStatus.CLOSED || !entry.effectiveOn().isAfter(term.endOn())))
			.sorted(NEWEST_FIRST).toList();
		var peopleById = new java.util.LinkedHashMap<UUID, com.clubee.server.modules.account.api.PersonName>();
		entries.forEach(entry -> peopleById.putIfAbsent(entry.person().id(), entry.person()));
		var people = peopleById.values().stream().sorted(Comparator.comparing(person -> person.fullName())).toList();
		var rows = entries.stream().filter(entry -> (kind == null || kind.equals(entry.kind())) && (userId == null || userId.equals(entry.person().id()))
			&& (from == null || !entry.effectiveOn().isBefore(from)) && (to == null || !entry.effectiveOn().isAfter(to))).toList();
		var slice = PositionQueryService.page(rows, page, size);
		return new PersonnelChangeListResponse(slice.content(), slice.page(), slice.size(), slice.totalElements(), slice.totalPages(),
			term == null ? null : new PersonnelChangeListResponse.Term(term.id(), term.name(), term.startOn(), term.endOn(), term.status() == TermStatus.CLOSED), people);
	}

	private String label(PositionResponse position) {
		return position == null ? null : position.roleRef().name() + " · " + position.scope().name();
	}
}
