package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.ClubGovernance;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.report.api.AuditEntry;
import com.clubee.server.modules.report.api.AuditLog;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class ClubGovernanceService implements ClubGovernance {
	private final ClubMutationLock locks;
	private final AccountDirectory accounts;
	private final MembershipQuery memberships;
	private final ClubPermissionQuery grants;
	private final TermApi terms;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final PositionAssignmentRepository positions;
	private final PositionService standing;
	private final PositionQueryService queries;
	private final PositionSnapshots snapshots;
	private final PositionJournal journal;
	private final GovernanceContinuity continuity;
	private final AuditLog audit;
	private final JsonMapper json;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public State findHolders(UUID clubId) {
		var term = terms.findCurrent(clubId);
		if (term.isEmpty()) return unresolved(Status.NO_CURRENT_TERM);
		var current = term.get();
		LocalDate today = LocalDate.now(clock);
		if (!clubId.equals(current.clubId()) || !TermStatus.CURRENT.contains(current.status())
				|| today.isBefore(current.startOn()) || !current.endOn().isAfter(current.startOn())) return unresolved(Status.INCONSISTENT_DATA);
		List<Holder> holders = new ArrayList<>();
		for (var member : memberships.findActiveByClub(clubId)) {
			if (member.status() != MemberStatus.ACTIVE || !clubId.equals(member.clubId())) return unresolved(Status.INCONSISTENT_DATA);
			var result = grants.permissionsOf(clubId, member.accountId());
			if (result.status() != ClubPermissionResult.Status.RESOLVED) return unresolved(Status.INCONSISTENT_DATA);
			Set<UUID> intersection = new HashSet<>(result.roleIdsByPermission().getOrDefault("ORG-06", Set.of()));
			intersection.retainAll(result.roleIdsByPermission().getOrDefault("ORG-11", Set.of()));
			if (!intersection.isEmpty()) holders.add(new Holder(member.accountId(), intersection));
		}
		List<PositionAssignment> presidents = new ArrayList<>();
		for (var position : positions.findByClubId(clubId)) {
			if (position.getRole() != PositionRole.PRESIDENT || position.getTermId() != null && !current.id().equals(position.getTermId())) continue;
			if (!StandingPositionPeriod.consistent(position, current)) return unresolved(Status.INCONSISTENT_DATA);
			if (position.getRevokedOn() != null && position.getRevokedOn().isBefore(today)) continue;
			if (position.getStartOn().isAfter(today)) return unresolved(Status.INCONSISTENT_DATA);
			if (StandingPositionPeriod.effective(position, current, today)) presidents.add(position);
		}
		if (presidents.size() > 1) return unresolved(Status.INCONSISTENT_DATA);
		var president = presidents.isEmpty() ? null : new President(presidents.getFirst().getId(), presidents.getFirst().getAccountId(), presidents.getFirst().getVersion());
		return new State(Status.RESOLVED, current.id(), holders, president);
	}

	@Override
	@Transactional
	public TransferResult forceTransfer(UUID clubId, TransferCommand command) {
		locks.acquire(clubId);
		if (command == null || command.administratorId() == null || !accounts.isActiveAdministrator(command.administratorId())) throw new BusinessException(ErrorCode.FORBIDDEN);
		if (command.candidateId() == null || command.expectedTermId() == null || command.reason().length() < 5 || command.reason().length() > 500) throw new BusinessException(ErrorCode.VALIDATION);
		var term = standing.running(clubId);
		if (!term.id().equals(command.expectedTermId())) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		var state = findHolders(clubId);
		if (state.status() != Status.RESOLVED || state.holders().isEmpty()) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		if (!Objects.equals(state.president(), command.expectedPresident())) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
		if (!memberships.findCurrent(clubId, command.candidateId()).map(member -> member.status() == MemberStatus.ACTIVE && clubId.equals(member.clubId())).orElse(false)) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		}
		if (state.president() != null && state.president().accountId().equals(command.candidateId())) throw new BusinessException(ErrorCode.INVALID_TRANSITION);
		var role = presidentRole(clubId, command.administratorId(), command.reason());
		if (role.getLevel() != 1 || role.getScopeType() != ScopeType.CLUB
				|| !permissions.findByRoleIdIn(List.of(role.getId())).stream().map(ClubRolePermission::getPermissionCode).collect(java.util.stream.Collectors.toSet()).containsAll(Set.of("ORG-06", "ORG-11"))) {
			throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		}
		LocalDate today = LocalDate.now(clock);
		PositionAssignment previous = state.president() == null ? null : positions.findByIdAndClubId(state.president().positionId(), clubId).orElseThrow(() -> new BusinessException(ErrorCode.VERSION_CONFLICT));
		String before = previous == null ? null : json.writeValueAsString(queries.response(previous, command.administratorId(), false));
		if (previous != null) {
			if (previous.getAssignmentSnapshot() == null) {
				var previousRole = roles.findByClubIdAndIdIn(clubId, List.of(previous.getClubRoleId())).stream().findFirst().orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
				snapshots.capture(previous, previousRole);
			}
			var beforePosition = queries.response(previous, command.administratorId(), false);
			previous.forceRevoke(today.minusDays(1), Instant.now(clock), command.reason());
			positions.saveAndFlush(previous);
			journal.record(previous, command.administratorId(), "REVOKE_ROLE", today, beforePosition, queries.response(previous, command.administratorId(), false), command.reason());
		}
		var next = PositionAssignment.assigned(clubId, command.candidateId(), role, clubId, today, term.endOn(), command.administratorId(), term.id(), null);
		snapshots.capture(next, role);
		positions.saveAndFlush(next);
		var after = queries.response(next, command.administratorId(), false);
		journal.record(next, command.administratorId(), "GRANT_ROLE", today, null, after, command.reason());
		continuity.require(clubId);
		audit.record(new AuditEntry(clubId, command.administratorId(), "FORCE_TRANSFER_PRESIDENT", "POSITION", next.getId(), command.reason(), before, json.writeValueAsString(after)));
		return new TransferResult(previous == null ? null : previous.getId(), next.getId(), next.getAccountId());
	}

	private ClubRole presidentRole(UUID clubId, UUID actorId, String reason) {
		var present = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.PRESIDENT);
		if (present.isPresent()) return present.get();
		if (roles.findByClubIdAndArchivedAtIsNull(clubId).stream().anyMatch(role -> PositionRole.PRESIDENT.title().equalsIgnoreCase(role.getName()))) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		var template = RoleTemplates.ALL.stream().filter(item -> item.key() == PositionRole.PRESIDENT).findFirst().orElseThrow();
		var role = roles.saveAndFlush(ClubRole.restored(clubId, template.key(), template.level(), template.scope(), template.color(), actorId));
		template.permissions().forEach(code -> permissions.save(ClubRolePermission.of(role.getId(), code)));
		audit.record(new AuditEntry(clubId, actorId, "RESTORE_ROLE_TEMPLATE", "ROLE", role.getId(), reason, null,
			json.writeValueAsString(Map.of("name", role.getName(), "level", role.getLevel(), "scopeType", role.getScopeType(), "permissions", template.permissions()))));
		return role;
	}

	private State unresolved(Status status) {
		return new State(status, null, List.of(), null);
	}
}
