package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingAppointments;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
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
@Transactional(readOnly = true)
class StandingAppointmentsService implements StandingAppointments {

	private final PositionAssignmentRepository positions;

	private final ClubRoleRepository roles;

	private final StandingPositions standing;

	private final PositionService rules;

	private final MembershipQuery memberships;

	private final TermApi terms;

	private final PositionSnapshots snapshots;

	private final PositionQueryService queries;

	private final PositionJournal journal;

	private final Clock clock;

	@Override
	public Map<UUID, ErrorCode> blocksOf(UUID clubId, UUID actorId, Collection<UUID> positionIds) {
		if (positionIds.isEmpty()) {
			return Map.of();
		}
		OptionalInt authority = standing.authorityOf(clubId, actorId, Permission.ORG_11);
		ErrorCode everywhere = authority.isEmpty() ? ErrorCode.FORBIDDEN
			: StandingPositionPeriod.assignmentBlock(terms.findCurrent(clubId).orElse(null), LocalDate.now(clock));
		Map<UUID, ClubRole> active = roles.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		Map<UUID, ErrorCode> blocks = new HashMap<>();
		for (PositionAssignment position : positions.findByClubIdAndIdIn(clubId, positionIds)) {
			ErrorCode block = !position.getRole().isStanding() ? templateBlock(active.values(), position.getRole())
				: everywhere != null ? everywhere
					: roleBlock(active.get(position.getClubRoleId()), authority.getAsInt());
			if (block != null) {
				blocks.put(position.getId(), block);
			}
		}
		return blocks;
	}

	@Override
	public Set<UUID> candidatesFor(UUID clubId, UUID positionId) {
		PositionAssignment former = require(clubId, positionId);
		return roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, List.of(former.getClubRoleId())).stream()
			.findFirst()
			.map(role -> candidates(former, role))
			.orElse(Set.of());
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void appoint(UUID clubId, UUID positionId, UUID accountId, UUID actorId, String reason) {
		PositionAssignment former = require(clubId, positionId);
		ErrorCode block = blocksOf(clubId, actorId, List.of(positionId)).get(positionId);
		if (block != null) {
			throw new BusinessException(block);
		}
		TermView term = rules.running(clubId);
		ClubRole role = roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, List.of(former.getClubRoleId())).stream()
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.ROLE_MISSING));
		rules.validateScope(clubId, role, former.getScopeId(), term);
		if (!candidates(former, role).contains(accountId)) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		}
		PositionAssignment position = PositionAssignment.assigned(clubId, accountId, role, former.getScopeId(),
			LocalDate.now(clock), term.endOn(), actorId, term.id(), null);
		snapshots.capture(position, role);
		positions.saveAndFlush(position);
		journal.record(position, actorId, "GRANT_ROLE", position.getStartOn(), null,
			queries.response(position, actorId, false), reason);
	}

	private Set<UUID> candidates(PositionAssignment former, ClubRole role) {
		LocalDate today = LocalDate.now(clock);
		Map<UUID, TermView> termsById = terms.listByClub(former.getClubId()).stream()
			.collect(Collectors.toMap(TermView::id, Function.identity()));
		Set<UUID> holders = positions.findByClubId(former.getClubId()).stream()
			.filter(position -> position.getClubRoleId().equals(role.getId())
				&& position.getScopeId().equals(former.getScopeId()))
			.filter(position -> StandingPositionPeriod.open(position, termsById.get(position.getTermId()), today))
			.map(PositionAssignment::getAccountId)
			.collect(Collectors.toSet());
		return memberships.findActiveByClub(former.getClubId()).stream()
			.filter(member -> PositionService.eligible(member, role, former.getScopeId()))
			.map(MembershipView::accountId)
			.filter(accountId -> !holders.contains(accountId))
			.collect(Collectors.toSet());
	}

	private static ErrorCode templateBlock(Collection<ClubRole> active, PositionRole kind) {
		return active.stream().anyMatch(role -> role.getTemplateKey() == kind) ? null : ErrorCode.ROLE_MISSING;
	}

	private static ErrorCode roleBlock(ClubRole role, int authority) {
		if (role == null) {
			return ErrorCode.ROLE_MISSING;
		}
		return role.getLevel() <= authority ? ErrorCode.LEVEL_TOO_HIGH : null;
	}

	private PositionAssignment require(UUID clubId, UUID positionId) {
		return positions.findByIdAndClubId(positionId, clubId)
			.filter(position -> position.getRole().isStanding())
			.orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
	}

}
