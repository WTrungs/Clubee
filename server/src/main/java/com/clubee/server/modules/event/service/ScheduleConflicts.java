package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.SessionParticipation;
import com.clubee.server.modules.event.dto.ScheduleConflictResponse;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ScheduleConflicts {

	private static final Set<EventStatus> LIVE = EnumSet.of(EventStatus.APPROVED, EventStatus.REGISTRATION_OPEN,
		EventStatus.ONGOING);

	private final EventRepository events;

	private final EventRegistrationRepository registrations;

	private final EventStaffRepository staff;

	private final SessionParticipation sessions;

	private final Clock clock;

	Map<UUID, List<ScheduleConflictResponse>> with(Event event, Set<UUID> accountIds) {
		if (accountIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<ScheduleConflictResponse>> conflicts = new HashMap<>();
		sessions.overlapping(accountIds, event.getStartAt(), event.getEndAt())
			.forEach(slot -> add(conflicts, slot.accountId(), "SESSION", slot.clubId().equals(event.getClubId()),
				slot.title(), slot.startAt(), slot.endAt()));
		Instant now = Instant.now(clock);
		List<Event> others = events.findOverlapping(event.getStartAt(), event.getEndAt()).stream()
			.filter(other -> !other.getId().equals(event.getId()) && LIVE.contains(other.effectiveStatus(now)))
			.toList();
		Map<UUID, Set<UUID>> participants = participantsOf(others);
		others.forEach(other -> participants.get(other.getId()).stream()
			.filter(accountIds::contains)
			.forEach(accountId -> add(conflicts, accountId, "EVENT", other.getClubId().equals(event.getClubId()),
				other.getName(), other.getStartAt(), other.getEndAt())));
		conflicts.values().forEach(rows -> rows.sort(Comparator.comparing(ScheduleConflictResponse::startAt)));
		return conflicts;
	}

	private Map<UUID, Set<UUID>> participantsOf(List<Event> others) {
		if (others.isEmpty()) {
			return Map.of();
		}
		Map<UUID, Set<UUID>> participants = others.stream()
			.collect(Collectors.toMap(Event::getId, other -> new HashSet<>()));
		List<UUID> ids = List.copyOf(participants.keySet());
		others.stream()
			.filter(other -> other.getLeadAccountId() != null)
			.forEach(other -> participants.get(other.getId()).add(other.getLeadAccountId()));
		registrations.findActiveByEventIds(ids).stream()
			.filter(registration -> !registration.isGuest())
			.forEach(registration -> participants.get(registration.getEventId()).add(registration.getAccountId()));
		for (EventStaff person : staff.findByEventIdInAndLeftAtIsNull(ids)) {
			participants.get(person.getEventId()).add(person.getAccountId());
		}
		return participants;
	}

	private static void add(Map<UUID, List<ScheduleConflictResponse>> conflicts, UUID accountId, String kind,
		boolean ownClub, String title, Instant startAt, Instant endAt) {
		conflicts.computeIfAbsent(accountId, id -> new ArrayList<>())
			.add(new ScheduleConflictResponse(kind, ownClub ? title : null, startAt, endAt));
	}

}
