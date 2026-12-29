package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventCoHostStatus;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.finance.api.EventFundAccess;
import com.clubee.server.modules.finance.api.EventFundSource;
import com.clubee.server.modules.finance.api.FundEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventFundSourceService implements EventFundSource {

	private final EventRepository eventRepository;

	private final EventStaffRepository staffRepository;

	private final EventCoHostRepository coHostRepository;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<FundEvent> find(Collection<UUID> eventIds) {
		Instant now = Instant.now(clock);
		return eventRepository.findByIdIn(eventIds).stream().map(event -> {
			EventStatus status = event.effectiveStatus(now);
			return new FundEvent(event.getId(), event.getName(), status.name(), event.getStartAt(),
				status == EventStatus.ENDED, status == EventStatus.CANCELLED);
		}).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public EventFundAccess accessOf(UUID clubId, UUID accountId) {
		List<Event> active = eventRepository.findByClubIdAndStatusIn(clubId, EventStatus.STAFF_ACTIVE);
		if (active.isEmpty()) {
			return EventFundAccess.NONE;
		}
		Set<UUID> activeIds = active.stream().map(Event::getId).collect(Collectors.toSet());
		Set<UUID> led = ledBy(active, clubId, accountId);
		Set<UUID> visible = new HashSet<>(led);
		visible.addAll(staffedBy(activeIds, clubId, accountId));
		visible.addAll(coHostedBy(activeIds, clubId, accountId));
		return new EventFundAccess(led, visible);
	}

	@Override
	@Transactional(readOnly = true)
	public List<UUID> coHostClubIdsOf(UUID eventId) {
		return coHostRepository.findByEventIdAndStatus(eventId, EventCoHostStatus.ACCEPTED).stream()
			.sorted(Comparator.comparing(EventCoHost::getInvitedAt).thenComparing(EventCoHost::getId))
			.map(EventCoHost::getCoHostClubId)
			.toList();
	}

	private Set<UUID> ledBy(List<Event> active, UUID clubId, UUID accountId) {
		Set<UUID> led = active.stream()
			.filter(event -> accountId.equals(event.getLeadAccountId()))
			.map(Event::getId)
			.collect(Collectors.toSet());
		return led.isEmpty() || guard.isActiveMember(clubId, accountId) ? led : Set.of();
	}

	private Set<UUID> staffedBy(Set<UUID> activeIds, UUID clubId, UUID accountId) {
		List<EventStaff> places = staffRepository.findByAccountIdAndLeftAtIsNull(accountId).stream()
			.filter(staff -> activeIds.contains(staff.getEventId()))
			.toList();
		if (places.isEmpty()) {
			return Set.of();
		}
		boolean member = guard.isRosterMember(clubId, accountId);
		return places.stream()
			.filter(staff -> member || staff.getKind() != EventStaffKind.MEMBER)
			.map(EventStaff::getEventId)
			.collect(Collectors.toSet());
	}

	private Set<UUID> coHostedBy(Set<UUID> activeIds, UUID clubId, UUID accountId) {
		Map<UUID, List<EventCoHost>> byClub = coHostRepository
			.findByHostClubIdAndStatus(clubId, EventCoHostStatus.ACCEPTED).stream()
			.filter(coHost -> activeIds.contains(coHost.getEventId()))
			.collect(Collectors.groupingBy(EventCoHost::getCoHostClubId));
		return byClub.entrySet().stream()
			.filter(entry -> guard.representsCoHost(entry.getKey(), accountId))
			.flatMap(entry -> entry.getValue().stream())
			.map(EventCoHost::getEventId)
			.collect(Collectors.toSet());
	}

}
