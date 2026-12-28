package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.EventPositionRecorder;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class EventPositionService implements EventPositionRecorder {
	private final ClubMutationLock locks;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final MembershipQuery memberships;
	private final EventRoleHolderQuery sources;
	private final PositionSnapshots snapshots;
	private final PositionQueryService queries;
	private final PositionJournal journal;
	private final Clock clock;
	private final PermissionAuthority authority;
	private final com.clubee.server.modules.org.api.ScopedPermissionQuery scoped;
	private final com.clubee.server.modules.org.repository.ClubRolePermissionRepository permissions;

	@Override
	@Transactional
	public void grant(UUID clubId, UUID actorId, UUID accountId, PositionRole kind, UUID eventId, UUID scopeId, UUID sourceClubId, String reason) {
		locks.acquire(clubId);
		if (kind != PositionRole.EVENT_LEAD && kind != PositionRole.SUBCOMMITTEE_LEAD) throw new BusinessException(ErrorCode.VALIDATION);
		if (!memberships.findCurrent(sourceClubId, accountId).map(member -> MemberStatus.WORKING.contains(member.status())).orElse(false)
			|| sources.findByClub(clubId).stream().noneMatch(holder -> holder.role() == kind && holder.accountId().equals(accountId)
				&& eventId.equals(holder.eventId()) && scopeId.equals(holder.subcommitteeId() == null ? holder.eventId() : holder.subcommitteeId()))) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		}
		var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, kind).orElseThrow(() -> new BusinessException(ErrorCode.ROLE_MISSING));
		String parentType = kind == PositionRole.EVENT_LEAD ? "CLUB" : "EVENT";
		UUID parentId = kind == PositionRole.EVENT_LEAD ? clubId : eventId;
		authority.requireLower(role.getLevel(), authority.require(clubId, actorId, kind == PositionRole.EVENT_LEAD ? "EVT-05" : "EVT-06", parentType, parentId));
		var grants = scoped.permissionsOf(clubId, actorId, parentType, parentId);
		if (grants.status() != com.clubee.server.modules.org.api.ClubPermissionResult.Status.RESOLVED
				|| !grants.roleIdsByPermission().keySet().containsAll(permissions.findByRoleIdIn(java.util.List.of(role.getId())).stream().map(permission -> permission.getPermissionCode()).toList())) {
			throw new BusinessException(ErrorCode.VALIDATION).withFieldError("leadUserId", "validation.role.permissions");
		}
		var existing = positions.findByClubId(clubId).stream().filter(position -> position.getRole() == kind && position.getRevokedAt() == null && position.getScopeId().equals(scopeId)).toList();
		if (existing.size() == 1 && existing.getFirst().getAccountId().equals(accountId)) return;
		for (var position : existing) finish(position, actorId, reason);
		var position = PositionAssignment.assigned(clubId, accountId, role, scopeId, LocalDate.now(clock), null, actorId, null, eventId);
		snapshots.capture(position, role);
		positions.saveAndFlush(position);
		var response = queries.response(position, actorId, false);
		journal.record(position, actorId, "GRANT_ROLE", position.getStartOn(), null, response, reason);
		journal.notifyChange(position, actorId, "GRANT_ROLE", position.getStartOn(), response);
	}

	@Override
	@Transactional
	public void finishScope(UUID clubId, UUID actorId, UUID scopeId, String reason) {
		locks.acquire(clubId);
		for (var position : positions.findByClubId(clubId)) {
			if (!position.getRole().isStanding() && position.getRole() != PositionRole.EVENT_CUSTOM && position.getRevokedAt() == null && scopeId.equals(position.getScopeId())) finish(position, actorId, reason);
		}
	}

	@Override
	@Transactional
	public void finishEvent(UUID clubId, UUID actorId, UUID eventId, String reason) {
		locks.acquire(clubId);
		for (var position : positions.findByClubId(clubId)) {
			if (!position.getRole().isStanding() && position.getRevokedAt() == null && eventId.equals(position.getEventId())) finish(position, actorId, reason);
		}
	}

	private void finish(PositionAssignment position, UUID actorId, String reason) {
		finish(position, actorId, reason, true);
	}

	@org.springframework.context.event.EventListener
	@Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
	public void membershipChanged(com.clubee.server.modules.member.api.MembershipStatusChanged change) {
		if (!MemberStatus.WORKING.contains(change.fromStatus()) || MemberStatus.WORKING.contains(change.toStatus())) return;
		locks.acquire(change.clubId());
		LocalDate today = LocalDate.now(clock);
		for (var position : positions.findByClubIdAndAccountId(change.clubId(), change.accountId())) {
			if (position.getRole() != PositionRole.EVENT_CUSTOM || position.getEndOn().isBefore(today)
				|| position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today) || position.getRevokedOn().isBefore(position.getStartOn()))) continue;
			finish(position, change.actorId(), change.reason() == null ? "Không còn tư cách thành viên hợp lệ" : change.reason());
		}
	}

	@Override
	@Transactional
	public void finishIneligibleForPerson(UUID clubId, UUID actorId, UUID eventId, UUID accountId, String reason) {
		locks.acquire(clubId);
		for (var position : positions.findByClubIdAndAccountId(clubId, accountId)) {
			if (!eventId.equals(position.getEventId()) || position.getRevokedAt() != null) continue;
			var role = roles.findByClubIdAndIdIn(clubId, java.util.List.of(position.getClubRoleId())).stream().findFirst()
				.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
			if (role.getTemplateKey() != null) continue;
			if (!sources.eligibleAccounts(clubId, position.getScopeType().name(), position.getScopeId()).contains(accountId)) {
				finish(position, actorId, reason);
			}
		}
	}

	private void finish(PositionAssignment position, UUID actorId, String reason, boolean notify) {
		var before = queries.response(position, actorId, false);
		position.finishEvent(LocalDate.now(clock), Instant.now(clock), reason == null || reason.isBlank() ? "Kết thúc chức vụ sự kiện" : reason);
		positions.saveAndFlush(position);
		var after = queries.response(position, actorId, false);
		journal.record(position, actorId, "REVOKE_ROLE", LocalDate.now(clock), before, after, position.getRevokeReason());
		if (notify) journal.notifyChange(position, actorId, "REVOKE_ROLE", LocalDate.now(clock), after);
	}

	@Override
	@Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
	public void transferForHandover(UUID clubId, UUID actorId, UUID accountId, UUID eventId) {
		replace(clubId, actorId, accountId, PositionRole.EVENT_LEAD, eventId, eventId, "Thay Trưởng BTC khi hoàn tất bàn giao",
			"Nhận bàn giao Trưởng BTC");
	}

	@Override
	@Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
	public void replaceHolder(UUID clubId, UUID actorId, UUID accountId, PositionRole role, UUID eventId, UUID scopeId, String reason) {
		if (role.isStanding()) throw new BusinessException(ErrorCode.VALIDATION);
		replace(clubId, actorId, accountId, role, eventId, scopeId, reason, reason);
	}

	private void replace(UUID clubId, UUID actorId, UUID accountId, PositionRole kind, UUID eventId, UUID scopeId,
			String finishReason, String grantReason) {
		locks.acquire(clubId);
		if (!memberships.findCurrent(clubId, accountId).map(member -> MemberStatus.WORKING.contains(member.status())).orElse(false)
			|| sources.findByClub(clubId).stream().noneMatch(holder -> holder.role() == kind && eventId.equals(holder.eventId())
				&& scopeId.equals(holder.subcommitteeId() == null ? holder.eventId() : holder.subcommitteeId())
				&& accountId.equals(holder.accountId()))) throw new BusinessException(ErrorCode.NOT_ELIGIBLE);
		var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, kind)
			.orElseThrow(() -> new BusinessException(ErrorCode.ROLE_MISSING));
		for (var position : positions.findByClubId(clubId)) {
			if (position.getRole() == kind && scopeId.equals(position.getScopeId()) && position.getRevokedAt() == null) {
				if (position.getAssignmentSnapshot() == null) snapshots.capture(position, role);
				finish(position, actorId, finishReason, false);
				finishIneligibleForPerson(clubId, actorId, eventId, position.getAccountId(), "Kết thúc role tùy chỉnh do không còn là Trưởng BTC hoặc nhân sự sự kiện");
			}
		}
		var position = PositionAssignment.assigned(clubId, accountId, role, scopeId, LocalDate.now(clock), null, actorId, null, eventId);
		snapshots.capture(position, role);
		positions.saveAndFlush(position);
		journal.record(position, actorId, "GRANT_ROLE", position.getStartOn(), null, queries.response(position, actorId, false), grantReason);
	}
}
