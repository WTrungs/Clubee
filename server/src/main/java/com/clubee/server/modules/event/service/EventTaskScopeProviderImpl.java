package com.clubee.server.modules.event.service;

import com.clubee.server.modules.event.api.EventGrants;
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
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

	private static final Set<EventStatus> BEFORE_APPROVAL = EnumSet.of(EventStatus.DRAFT, EventStatus.PENDING_APPROVAL);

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
	public List<EventScopeInfo> listAssignableEventScopes(UUID clubId, UUID accountId) {
		Instant now = Instant.now(clock);
		boolean clubWide = heldClubWide(clubId, accountId, Permission.TASK_01);
		List<EventScopeInfo> scopes = new ArrayList<>();
		for (Event event : clubWide ? runningEvents(clubId, now) : runningEventsOf(clubId, accountId, now)) {
			boolean managesEvent = clubWide || guard.can(event, accountId, "TASK-01");
			if (managesEvent) {
				scopes.add(toEventScope(event, now));
			}
			for (EventSubcommittee sub : subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(event.getId())) {
				if (managesEvent || guard.canScope(clubId, accountId, "TASK-01", "SUBCOMMITTEE", sub.getId())) {
					scopes.add(toSubcommitteeScope(event, sub, now));
				}
			}
		}
		return scopes;
	}

	@Override
	@Transactional(readOnly = true)
	public List<EventScopeInfo> listManagedEvents(UUID clubId, UUID accountId, Permission permission) {
		Instant now = Instant.now(clock);
		if (heldClubWide(clubId, accountId, permission)) {
			return eventRepository.findByClubIdOrderByStartAtDescIdDesc(clubId).reversed().stream()
				.filter(event -> !BEFORE_APPROVAL.contains(event.effectiveStatus(now)))
				.map(event -> toEventScope(event, now))
				.toList();
		}
		return runningEventsOf(clubId, accountId, now).reversed().stream()
			.filter(event -> guard.can(event, accountId, permission.code()))
			.map(event -> toEventScope(event, now))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public EventGrants grantsInRunningEvents(UUID clubId, UUID accountId) {
		List<Event> running = runningEventsOf(clubId, accountId, Instant.now(clock));
		if (running.isEmpty()) {
			return EventGrants.NONE;
		}
		Set<Permission> inEvents = EnumSet.noneOf(Permission.class);
		running.forEach(event -> inEvents.addAll(guard.permissionsAt(clubId, accountId, AccessScope.event(event.getId()))));
		Set<Permission> inSubcommittees = EnumSet.copyOf(inEvents);
		Set<UUID> runningIds = running.stream().map(Event::getId).collect(Collectors.toSet());
		staffRepository.findByAccountIdAndLeftAtIsNull(accountId).stream()
			.filter(place -> runningIds.contains(place.getEventId()))
			.map(place -> AccessScope.subcommittee(place.getSubcommitteeId(), place.getEventId()))
			.distinct()
			.forEach(scope -> inSubcommittees.addAll(guard.permissionsAt(clubId, accountId, scope)));
		return new EventGrants(inEvents, inSubcommittees);
	}

	private boolean heldClubWide(UUID clubId, UUID accountId, Permission permission) {
		return guard.canScope(clubId, accountId, permission.code(), "CLUB", clubId);
	}

	private List<Event> runningEvents(UUID clubId, Instant now) {
		return eventRepository.findByClubIdOrderByStartAtDescIdDesc(clubId).stream()
			.filter(event -> event.effectiveStatus(now).isStaffActive())
			.toList();
	}

	private List<Event> runningEventsOf(UUID clubId, UUID accountId, Instant now) {
		Set<UUID> staffed = staffedEventIds(accountId);
		return runningEvents(clubId, now).stream()
			.filter(event -> accountId.equals(event.getLeadAccountId()) || staffed.contains(event.getId()))
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean can(Permission permission, UUID clubId, String scopeType, UUID scopeId, UUID accountId) {
		return guard.canScope(clubId, accountId, permission.code(), scopeType, scopeId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, String> staffRolesOf(UUID clubId, UUID eventId) {
		Map<UUID, String> roles = new LinkedHashMap<>();
		eventRepository.findByIdAndClubId(eventId, clubId)
			.map(Event::getLeadAccountId)
			.ifPresent(leadId -> roles.put(leadId, "Trưởng BTC"));
		Map<UUID, String> subcommitteeNames = subcommitteeRepository.findByEventIdOrderByCreatedAtAscIdAsc(eventId)
			.stream()
			.collect(Collectors.toMap(EventSubcommittee::getId, EventSubcommittee::getName));
		for (EventStaff staff : staffRepository.findByEventIdAndLeftAtIsNull(eventId)) {
			String kind = switch (staff.getKind()) {
				case COLLABORATOR -> " - CTV";
				case CO_HOST -> " - CLB đồng tổ chức";
				default -> "";
			};
			roles.putIfAbsent(staff.getAccountId(),
				"Tiểu ban " + subcommitteeNames.getOrDefault(staff.getSubcommitteeId(), "") + kind);
		}
		return roles;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isEventParticipant(UUID eventId, UUID accountId) {
		return eventRepository.findById(eventId)
			.filter(event -> guard.isEventLead(event, accountId) || guard.isEventStaff(event, accountId))
			.isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> staffedEventIds(UUID accountId) {
		Set<UUID> joined = staffRepository.findByAccountIdAndLeftAtIsNull(accountId).stream()
			.map(EventStaff::getEventId)
			.collect(Collectors.toSet());
		return joined.isEmpty() ? Set.of() : eventRepository.findByIdIn(joined).stream()
			.filter(event -> event.getStatus().isStaffActive())
			.map(Event::getId)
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
