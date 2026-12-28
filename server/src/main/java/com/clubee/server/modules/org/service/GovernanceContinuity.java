package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class GovernanceContinuity {
	private final MembershipQuery memberships;
	private final TermApi terms;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final Clock clock;

	static final Set<String> ADMINISTRATION = Set.of("ORG-06", "ORG-11");

	record Interval(LocalDate start, LocalDate end) {
	}

	void require(UUID clubId) {
		var term = terms.findCurrent(clubId).orElseThrow(() -> new BusinessException(ErrorCode.NO_RUNNING_TERM));
		LocalDate today = LocalDate.now(clock);
		if (today.isBefore(term.startOn()) || !term.endOn().isAfter(term.startOn())) throw new BusinessException(ErrorCode.FORBIDDEN);
		var activeMembers = memberships.findActiveByClub(clubId).stream().map(member -> member.accountId()).collect(Collectors.toSet());
		var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
		var byId = activeRoles.stream().collect(Collectors.toMap(role -> role.getId(), Function.identity()));
		Map<UUID, Set<String>> codes = new HashMap<>();
		permissions.findByRoleIdIn(byId.keySet()).forEach(permission -> codes.computeIfAbsent(permission.getRoleId(), ignored -> new HashSet<>()).add(permission.getPermissionCode()));
		var intervals = new ArrayList<Interval>();
		for (var position : positions.findByClubId(clubId)) {
			if (position.getScopeType() != ScopeType.CLUB || !position.getRole().isStanding()
					|| !activeMembers.contains(position.getAccountId())) continue;
			if (position.getTermId() != null && !term.id().equals(position.getTermId())) continue;
			if (position.getRevokedAt() != null && position.getRevokedOn() == null
					&& position.getEndOn() != null && position.getEndOn().isBefore(today)) continue;
			if (!StandingPositionPeriod.consistent(position, term) || !clubId.equals(position.getScopeId())) {
				throw new BusinessException(ErrorCode.FORBIDDEN);
			}
			if (position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today) || position.getRevokedOn().isBefore(position.getStartOn()))) continue;
			if (position.getEndOn().isBefore(today) && !position.getEndOn().equals(term.endOn())) continue;
			var role = byId.get(position.getClubRoleId());
			if (role == null || role.getScopeType() != ScopeType.CLUB || (role.getTemplateKey() == null
					? position.getRole() != PositionRole.CUSTOM : role.getTemplateKey() != position.getRole())) {
				throw new BusinessException(ErrorCode.FORBIDDEN);
			}
			if (!codes.getOrDefault(role.getId(), Set.of()).containsAll(ADMINISTRATION)) continue;
			LocalDate end = position.getRevokedOn() != null ? position.getRevokedOn() : position.getEndOn();
			if (position.getRevokedOn() == null && end.equals(term.endOn())) end = LocalDate.MAX;
			LocalDate start = position.getStartOn();
			if (role.getValidFrom() != null && role.getValidFrom().isAfter(start)) start = role.getValidFrom();
			if (role.getValidUntil() != null && role.getValidUntil().isBefore(end)) end = role.getValidUntil();
			if (!end.isBefore(start)) intervals.add(new Interval(start, end));
		}
		LocalDate through = today.isAfter(term.endOn()) ? LocalDate.MAX : term.endOn();
		if (!covers(intervals, today, through)) throw new BusinessException(ErrorCode.LAST_ROLE_ADMIN);
	}

	static boolean covers(java.util.List<Interval> intervals, LocalDate from, LocalDate through) {
		LocalDate next = from;
		for (var interval : intervals.stream().sorted(Comparator.comparing(Interval::start)).toList()) {
			if (interval.end().isBefore(next)) continue;
			if (interval.start().isAfter(next)) return false;
			if (!interval.end().isBefore(through)) return true;
			next = interval.end().plusDays(1);
		}
		return false;
	}
}
