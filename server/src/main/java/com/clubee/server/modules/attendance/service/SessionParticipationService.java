package com.clubee.server.modules.attendance.service;

import com.clubee.server.modules.attendance.entity.Session;
import com.clubee.server.modules.attendance.entity.SessionRegistration;
import com.clubee.server.modules.attendance.repository.SessionRegistrationRepository;
import com.clubee.server.modules.attendance.repository.SessionRepository;
import com.clubee.server.modules.event.api.SessionParticipation;
import com.clubee.server.modules.event.api.SessionSlot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class SessionParticipationService implements SessionParticipation {

	private final SessionRepository sessions;

	private final SessionRegistrationRepository registrations;

	private final MembershipQuery memberships;

	@Override
	@Transactional(readOnly = true)
	public List<SessionSlot> overlapping(Set<UUID> accountIds, Instant from, Instant to) {
		if (accountIds.isEmpty()) {
			return List.of();
		}
		List<Session> held = sessions.findHeldBetween(from, to);
		if (held.isEmpty()) {
			return List.of();
		}
		Map<UUID, Set<UUID>> registered = registrations
			.findActiveBySessionIds(held.stream().map(Session::getId).toList()).stream()
			.collect(Collectors.groupingBy(SessionRegistration::getSessionId,
				Collectors.mapping(SessionRegistration::getAccountId, Collectors.toSet())));
		Map<UUID, List<MembershipView>> working = new HashMap<>();
		return held.stream()
			.flatMap(session -> attendeesOf(session, registered.getOrDefault(session.getId(), Set.of()), working)
				.filter(accountIds::contains)
				.distinct()
				.map(accountId -> new SessionSlot(accountId, session.getClubId(), session.getTitle(),
					session.getStartAt(), session.getEndAt())))
			.toList();
	}

	private Stream<UUID> attendeesOf(Session session, Set<UUID> registered, Map<UUID, List<MembershipView>> working) {
		if (session.getCapacity() != null) {
			return registered.stream();
		}
		return Stream.concat(registered.stream(),
			working.computeIfAbsent(session.getClubId(), memberships::findWorkingByClub).stream()
				.filter(member -> session.getDepartmentId() == null
					|| session.getDepartmentId().equals(member.mainDepartmentId()))
				.map(MembershipView::accountId));
	}

}
