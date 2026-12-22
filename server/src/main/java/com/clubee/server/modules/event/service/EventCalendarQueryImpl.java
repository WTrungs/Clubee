package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventCalendarEntry;
import com.clubee.server.modules.event.api.EventCalendarQuery;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventRegistrationRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventCalendarQueryImpl implements EventCalendarQuery {

	private final EventRepository eventRepository;

	private final EventStaffRepository staffRepository;

	private final EventRegistrationRepository registrationRepository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<EventCalendarEntry> findMyEvents(UUID accountId, Set<UUID> memberClubIds, Instant from, Instant to) {
		Instant now = Instant.now(clock);
		Map<UUID, Event> candidates = new LinkedHashMap<>();
		if (!memberClubIds.isEmpty()) {
			for (Event e : eventRepository.findOverlappingByClubIds(memberClubIds, from, to)) {
				candidates.put(e.getId(), e);
			}
		}

		Set<UUID> staffEventIds = new HashSet<>();
		for (EventStaff staff : staffRepository.findByAccountIdAndLeftAtIsNull(accountId)) {
			staffEventIds.add(staff.getEventId());
		}
		Map<UUID, EventRegistration> regByEvent = new HashMap<>();
		for (EventRegistration reg : registrationRepository.findActiveByAccountId(accountId)) {
			regByEvent.put(reg.getEventId(), reg);
		}

		Set<UUID> extraIds = new HashSet<>();
		for (UUID id : staffEventIds) {
			if (!candidates.containsKey(id)) {
				extraIds.add(id);
			}
		}
		for (UUID id : regByEvent.keySet()) {
			if (!candidates.containsKey(id)) {
				extraIds.add(id);
			}
		}
		if (!extraIds.isEmpty()) {
			for (Event e : eventRepository.findByIdIn(extraIds)) {
				if (e.getStartAt().isBefore(to) && e.getEndAt().isAfter(from)) {
					candidates.put(e.getId(), e);
				}
			}
		}

		List<EventCalendarEntry> entries = new ArrayList<>();
		for (Event event : candidates.values()) {
			EventStatus eff = event.effectiveStatus(now);
			if (eff == EventStatus.DRAFT || eff == EventStatus.PENDING_APPROVAL) {
				continue;
			}
			List<String> relations = new ArrayList<>();
			EventRegistration reg = regByEvent.get(event.getId());
			if (reg != null) {
				relations.add(reg.getStatus() == EventRegistrationStatus.WAITLISTED ? "WAITLISTED" : "REGISTERED");
			}
			if (Objects.equals(event.getLeadAccountId(), accountId) || staffEventIds.contains(event.getId())) {
				relations.add("STAFF");
			}
			if (relations.isEmpty() && memberClubIds.contains(event.getClubId()) && event.isRegistrationOpen(now)) {
				relations.add("OPEN");
			}
			if (relations.isEmpty()) {
				continue;
			}
			entries.add(new EventCalendarEntry(
				event.getId(),
				event.getClubId(),
				event.getClubName(),
				event.getName(),
				event.getStartAt(),
				event.getEndAt(),
				event.getLocation(),
				List.copyOf(relations),
				eff == EventStatus.CANCELLED));
		}
		return entries;
	}

}
