package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventScopeInfo;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventTaskScopeProviderImpl implements EventTaskScopeProvider {

	private final EventRepository eventRepository;

	private final EventSubcommitteeRepository subcommitteeRepository;

	private final EventStaffRepository staffRepository;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public Optional<EventScopeInfo> findScope(UUID clubId, String scopeType, UUID scopeId) {
		if (scopeId == null) {
			return Optional.empty();
		}
		Instant now = Instant.now(clock);
		if ("EVENT".equals(scopeType)) {
			return eventRepository.findByIdAndClubId(scopeId, clubId)
				.map(e -> toEventScope(e, now));
		}
		if ("SUBCOMMITTEE".equals(scopeType)) {
			return subcommitteeRepository.findByIdAndClubId(scopeId, clubId)
				.flatMap(sub -> eventRepository.findByIdAndClubId(sub.getEventId(), clubId)
					.map(e -> toSubcommitteeScope(e, sub, now)));
		}
		return Optional.empty();
	}

	@Override
	@Transactional(readOnly = true)
	public List<EventScopeInfo> listAssignableEventScopes(UUID clubId, UUID accountId, boolean clubWideAssign) {
		Instant now = Instant.now(clock);
		List<Event> events = eventRepository.findByClubIdOrderByStartAtDescIdDesc(clubId);
		List<EventScopeInfo> scopes = new ArrayList<>();
		for (Event event : events) {
			EventStatus eff = event.effectiveStatus(now);
			if (!eff.isStaffActive()) {
				continue;
			}
			boolean managesEvent = guard.can(event, accountId, "TASK-01");
			if (managesEvent) {
				scopes.add(toEventScope(event, now));
			}
			for (EventSubcommittee sub : subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(event.getId())) {
				if (guard.canScope(clubId, accountId, "TASK-01", "SUBCOMMITTEE", sub.getId())) {
					scopes.add(toSubcommitteeScope(event, sub, now));
				}
			}
		}
		return scopes;
	}

	@Override
	@Transactional(readOnly = true)
	public List<EventScopeInfo> listManagedEvents(UUID clubId, UUID accountId, boolean isBoard) {
		Instant now = Instant.now(clock);
		List<EventScopeInfo> result = new ArrayList<>();
		for (Event event : eventRepository.findByClubIdOrderByStartAtDescIdDesc(clubId)) {
			EventStatus eff = event.effectiveStatus(now);
			if (eff == EventStatus.DRAFT || eff == EventStatus.PENDING_APPROVAL) {
				continue;
			}
			if (guard.can(event, accountId, "TASK-06")) {
				result.add(toEventScope(event, now));
			}
		}
		return result;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean canManageEventScope(UUID clubId, String scopeType, UUID scopeId, UUID accountId, boolean clubWide) {
		return guard.canScope(clubId, accountId, "TASK-01", scopeType, scopeId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isEventParticipant(UUID eventId, UUID accountId) {
		if (eventRepository.findById(eventId)
				.filter(e -> Objects.equals(e.getLeadAccountId(), accountId))
				.filter(e -> guard.isRosterMember(e.getClubId(), accountId))
				.isPresent()) {
			return true;
		}
		return staffRepository.existsByEventIdAndAccountIdAndLeftAtIsNull(eventId, accountId);
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> staffedEventIds(UUID accountId) {
		return staffRepository.findByAccountIdAndLeftAtIsNull(accountId).stream()
			.map(EventStaff::getEventId)
			.collect(Collectors.toSet());
	}

	private EventScopeInfo toEventScope(Event event, Instant now) {
		EventStatus eff = event.effectiveStatus(now);
		Set<UUID> members = new LinkedHashSet<>();
		if (event.getLeadAccountId() != null && guard.isActiveMember(event.getClubId(), event.getLeadAccountId())) {
			members.add(event.getLeadAccountId());
		}
		for (EventStaff staff : staffRepository.findByEventIdAndLeftAtIsNull(event.getId())) {
			if (isAssignableStaff(event.getClubId(), staff)) {
				members.add(staff.getAccountId());
			}
		}
		return new EventScopeInfo(
			"EVENT", event.getId(), event.getName(), event.getId(), event.getName(),
			eff.name(), eff.isLocked(), lockReason(eff), event.getLeadAccountId(), List.copyOf(members));
	}

	private EventScopeInfo toSubcommitteeScope(Event event, EventSubcommittee sub, Instant now) {
		EventStatus eff = event.effectiveStatus(now);
		Set<UUID> members = new LinkedHashSet<>();
		if (sub.getLeadAccountId() != null && guard.isActiveMember(event.getClubId(), sub.getLeadAccountId())) {
			members.add(sub.getLeadAccountId());
		}
		for (EventStaff staff : staffRepository.findBySubcommitteeIdAndLeftAtIsNull(sub.getId())) {
			if (isAssignableStaff(event.getClubId(), staff)) {
				members.add(staff.getAccountId());
			}
		}
		return new EventScopeInfo(
			"SUBCOMMITTEE", sub.getId(), sub.getName(), event.getId(), event.getName(),
			eff.name(), eff.isLocked(), lockReason(eff), sub.getLeadAccountId(), List.copyOf(members));
	}

	private boolean isAssignableStaff(UUID hostClubId, EventStaff staff) {
		if (staff.getKind() == EventStaffKind.COLLABORATOR) {
			return true;
		}
		if (staff.getKind() == EventStaffKind.CO_HOST) {
			return staff.getSourceClubId() != null && guard.isActiveMember(staff.getSourceClubId(), staff.getAccountId());
		}
		return guard.isActiveMember(hostClubId, staff.getAccountId());
	}

	private static String lockReason(EventStatus status) {
		if (status == EventStatus.CLOSED) {
			return "Sự kiện đã đóng nên công việc chỉ xem được.";
		}
		if (status == EventStatus.CANCELLED) {
			return "Sự kiện đã hủy nên công việc chỉ xem được.";
		}
		return null;
	}

}
