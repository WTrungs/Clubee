package com.clubee.server.modules.event.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.event.repository.EventRepository;
import com.clubee.server.modules.event.repository.EventSubcommitteeRepository;
import com.clubee.server.modules.event.repository.EventStaffRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.EventRoleHolderView;
import com.clubee.server.modules.org.api.EventRoleScope;
import com.clubee.server.modules.org.api.PositionRole;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventRoleHolderQueryImpl implements EventRoleHolderQuery {
	private final EventRepository events;
	private final EventSubcommitteeRepository subcommittees;
	private final EventStaffRepository staff;
	private final MembershipQuery memberships;
	private final Clock clock;
	private final EventStaffEligibility eligibility;

	@Override
	@Transactional(readOnly = true)
	public List<EventRoleHolderView> findByClub(UUID clubId) {
		Instant now = Instant.now(clock);
		var active = events.findByClubIdOrderByStartAtDescIdDesc(clubId).stream()
			.filter(event -> event.effectiveStatus(now).isStaffActive()).toList();
		if (active.isEmpty()) {
			return List.of();
		}
		Set<UUID> working = memberships.findWorkingByClub(clubId).stream()
			.filter(member -> MemberStatus.WORKING.contains(member.status()))
			.map(MembershipView::accountId).collect(Collectors.toSet());
		List<EventRoleHolderView> result = new ArrayList<>();
		for (var event : active) {
			if (working.contains(event.getLeadAccountId())) {
				result.add(new EventRoleHolderView(PositionRole.EVENT_LEAD, event.getLeadAccountId(), event.getId(), null));
			}
		}
		var ids = active.stream().map(event -> event.getId()).toList();
		var currentStaff = staff.findByEventIdInAndLeftAtIsNull(ids);
		for (var sub : subcommittees.findByEventIdInOrderByCreatedAtAscIdAsc(ids)) {
			UUID lead = sub.getLeadAccountId();
			if (lead == null) continue;
			var candidates = currentStaff.stream().filter(person -> lead.equals(person.getAccountId())
				&& sub.getId().equals(person.getSubcommitteeId())).toList();
			if (candidates.size() != 1) throw new BusinessException(ErrorCode.FORBIDDEN);
			if (eligibility.canLead(clubId, sub.getEventId(), candidates.getFirst())) {
				result.add(new EventRoleHolderView(PositionRole.SUBCOMMITTEE_LEAD, lead, sub.getEventId(), sub.getId()));
			}
		}
		return List.copyOf(result);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<EventRoleScope> findScope(UUID clubId, String scopeType, UUID scopeId) {
		if ("EVENT".equals(scopeType)) {
			return events.findByIdAndClubId(scopeId, clubId)
				.map(event -> new EventRoleScope(event.getId(), event.effectiveStatus(Instant.now(clock)).isStaffActive(), event.getName()));
		}
		if (!"SUBCOMMITTEE".equals(scopeType)) return Optional.empty();
		return subcommittees.findByIdAndClubId(scopeId, clubId)
			.flatMap(sub -> events.findByIdAndClubId(sub.getEventId(), clubId)
				.map(event -> new EventRoleScope(event.getId(), event.effectiveStatus(Instant.now(clock)).isStaffActive(), "Tiểu ban " + sub.getName())));
	}
}
