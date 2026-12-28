package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventCoHost;
import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.entity.EventSubcommittee;
import com.clubee.server.modules.event.repository.EventCoHostRepository;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.org.api.EventPositionRecorder;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class MemberEventDutiesService implements MemberEventDuties {

	private final EventRepository events;

	private final EventSubcommitteeRepository subcommittees;

	private final EventStaffRepository staff;

	private final EventCoHostRepository coHosts;

	private final EventPositionRecorder positions;

	private final EventNotices notices;

	private final EventGuard guard;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> coHostSubcommitteesOf(UUID accountId) {
		return staff.findByAccountIdAndKind(accountId, EventStaffKind.CO_HOST).stream()
			.map(EventStaff::getSubcommitteeId)
			.collect(Collectors.toSet());
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> activeCoHostSubcommitteesOf(UUID homeClubId, UUID accountId) {
		return activeCoHostRows(homeClubId, accountId).stream()
			.map(EventStaff::getSubcommitteeId)
			.collect(Collectors.toSet());
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> hostClubsOf(UUID homeClubId, UUID accountId) {
		return Set.copyOf(staff.findHostClubIds(homeClubId, accountId));
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, EventDutyScope> describe(Collection<UUID> scopeIds) {
		if (scopeIds.isEmpty()) {
			return Map.of();
		}
		List<EventSubcommittee> subs = subcommittees.findByIdIn(scopeIds);
		List<UUID> eventIds = new ArrayList<>(scopeIds);
		subs.forEach(sub -> eventIds.add(sub.getEventId()));
		Map<UUID, Event> byId = events.findByIdIn(eventIds).stream()
			.collect(Collectors.toMap(Event::getId, Function.identity()));
		Instant now = Instant.now(clock);
		Map<UUID, EventDutyScope> scopes = new HashMap<>();
		byId.values().forEach(event -> scopes.put(event.getId(), new EventDutyScope(event.getId(), event.getClubId(),
			event.getId(), event.getName(), null, lifecycleOf(event, now), event.getLeadAccountId())));
		subs.forEach(sub -> {
			Event event = byId.get(sub.getEventId());
			if (event != null) {
				scopes.put(sub.getId(), new EventDutyScope(sub.getId(), event.getClubId(), event.getId(),
					event.getName(), sub.getName(), lifecycleOf(event, now), sub.getLeadAccountId()));
			}
		});
		return scopes;
	}

	@Override
	@Transactional(readOnly = true)
	public Set<UUID> leadsOfSiblingSubcommittees(UUID subcommitteeId) {
		return subcommittees.findByIdIn(List.of(subcommitteeId)).stream()
			.flatMap(sub -> subcommittees.findByEventIdOrderByCreatedAtAscIdAsc(sub.getEventId()).stream())
			.filter(sibling -> !sibling.getId().equals(subcommitteeId))
			.map(EventSubcommittee::getLeadAccountId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void replaceLead(UUID clubId, UUID scopeId, UUID accountId, UUID actorId, String reason) {
		Optional<EventSubcommittee> subcommittee = subcommittees.findByIdAndClubId(scopeId, clubId);
		Event event = events
			.findByIdAndClubIdForUpdate(subcommittee.map(EventSubcommittee::getEventId).orElse(scopeId), clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.EVENT_NOT_FOUND));
		if (!event.effectiveStatus(Instant.now(clock)).isStaffActive()) {
			throw new BusinessException(ErrorCode.EVENT_READ_ONLY);
		}
		if (subcommittee.isPresent()) {
			replaceSubcommitteeLead(event, subcommittee.get(), accountId, actorId, reason);
			return;
		}
		event.transferLead(accountId);
		events.saveAndFlush(event);
		positions.replaceHolder(clubId, actorId, accountId, PositionRole.EVENT_LEAD, event.getId(), event.getId(),
			reason);
		notices.leadChosen(event, actorId);
	}

	private void replaceSubcommitteeLead(Event event, EventSubcommittee subcommittee, UUID accountId, UUID actorId,
		String reason) {
		if (leadsOfSiblingSubcommittees(subcommittee.getId()).contains(accountId)) {
			throw new BusinessException(ErrorCode.LEAD_TAKEN);
		}
		joinAsMember(event, subcommittee, accountId);
		UUID previousLeadId = subcommittee.getLeadAccountId();
		subcommittee.assignLead(accountId);
		subcommittees.saveAndFlush(subcommittee);
		positions.replaceHolder(event.getClubId(), actorId, accountId, PositionRole.SUBCOMMITTEE_LEAD, event.getId(),
			subcommittee.getId(), reason);
		notices.subcommitteeLeadChosen(event, subcommittee, previousLeadId, reason, actorId);
	}

	private void joinAsMember(Event event, EventSubcommittee subcommittee, UUID accountId) {
		Optional<EventStaff> current = staff.findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(subcommittee.getId(),
			accountId);
		if (current.filter(row -> row.getKind() == EventStaffKind.MEMBER).isPresent()) {
			return;
		}
		Instant now = Instant.now(clock);
		current.ifPresent(row -> {
			row.leave(now);
			staff.saveAndFlush(row);
		});
		staff.saveAndFlush(EventStaff.join(event.getId(), subcommittee.getId(), accountId, EventStaffKind.MEMBER, false,
			now));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void withdraw(UUID clubId, UUID accountId, UUID actorId, String reason) {
		Instant now = Instant.now(clock);
		withdrawFromOwnEvents(clubId, accountId, actorId, reason, now);
		withdrawFromSharedEvents(clubId, accountId, actorId, now);
	}

	private void withdrawFromOwnEvents(UUID clubId, UUID accountId, UUID actorId, String reason, Instant now) {
		List<Event> clubEvents = events.findByClubIdOrderByStartAtDescIdDesc(clubId);
		if (clubEvents.isEmpty()) {
			return;
		}
		List<Event> unlocked = clubEvents.stream().filter(event -> !event.effectiveStatus(now).isLocked()).toList();
		for (Event event : unlocked) {
			if (accountId.equals(event.getLeadAccountId())) {
				positions.finishScope(clubId, actorId, event.getId(), reason);
				event.clearLead();
				events.saveAndFlush(event);
			}
		}
		releaseSubcommittees(clubId, unlocked.stream().map(Event::getId).toList(), accountId, actorId, reason);
		leaveAll(staff.findByEventIdInAndAccountIdAndLeftAtIsNull(clubEvents.stream().map(Event::getId).toList(),
			accountId), now);
	}

	private void withdrawFromSharedEvents(UUID clubId, UUID accountId, UUID actorId, Instant now) {
		List<EventStaff> rows = activeCoHostRows(clubId, accountId);
		if (rows.isEmpty()) {
			return;
		}
		String fullName = guard.fullNameOf(accountId);
		List<Event> shared = events.findByIdIn(rows.stream().map(EventStaff::getEventId).distinct().toList());
		Map<UUID, String> homeNames = new HashMap<>();
		for (Event event : shared) {
			String homeName = coHosts.findByEventIdOrderByInvitedAtDescIdDesc(event.getId()).stream()
				.filter(coHost -> clubId.equals(coHost.getCoHostClubId()))
				.map(EventCoHost::getCoHostClubName)
				.findFirst()
				.orElse("CLB đồng tổ chức");
			homeNames.put(event.getId(), homeName);
			if (!event.effectiveStatus(now).isLocked()) {
				releaseSubcommittees(event.getClubId(), List.of(event.getId()), accountId, actorId,
					"Đã rời " + homeName + ".");
			}
		}
		leaveAll(rows, now);
		shared.stream()
			.filter(event -> event.effectiveStatus(now).isStaffActive())
			.forEach(event -> notices.coHostStaffLeft(event, fullName, homeNames.get(event.getId()), actorId));
	}

	private void releaseSubcommittees(UUID clubId, List<UUID> eventIds, UUID accountId, UUID actorId, String reason) {
		if (eventIds.isEmpty()) {
			return;
		}
		subcommittees.findByEventIdInOrderByCreatedAtAscIdAsc(eventIds).stream()
			.filter(sub -> accountId.equals(sub.getLeadAccountId()))
			.forEach(sub -> {
				positions.finishScope(clubId, actorId, sub.getId(), reason);
				sub.clearLead();
				subcommittees.saveAndFlush(sub);
			});
	}

	private void leaveAll(List<EventStaff> rows, Instant now) {
		rows.forEach(row -> {
			row.leave(now);
			staff.save(row);
		});
	}

	private List<EventStaff> activeCoHostRows(UUID homeClubId, UUID accountId) {
		return staff.findByAccountIdAndKind(accountId, EventStaffKind.CO_HOST).stream()
			.filter(row -> row.isActive() && homeClubId.equals(row.getSourceClubId()))
			.toList();
	}

	private static EventLifecycle lifecycleOf(Event event, Instant now) {
		EventStatus status = event.effectiveStatus(now);
		if (status == EventStatus.CANCELLED) {
			return EventLifecycle.CANCELLED;
		}
		return status == EventStatus.CLOSED ? EventLifecycle.CLOSED : EventLifecycle.OPEN;
	}

}
