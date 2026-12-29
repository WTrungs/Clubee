package com.clubee.server.modules.org.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.Department;
import com.clubee.server.modules.org.entity.PermissionGroup;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PermissionGroupRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class OrgProvisioningService implements OrgProvisioning {

	private final ClubMutationLock clubMutationLock;

	private final DepartmentRepository departmentRepository;

	private final ClubRoleRepository clubRoleRepository;

	private final ClubRolePermissionRepository rolePermissionRepository;

	private final PermissionGroupRepository permissionGroupRepository;

	private final PositionAssignmentRepository positionRepository;

	private final PositionSnapshots snapshots;

	private final JsonMapper jsonMapper;

	@Override
	@Transactional
	public UUID createDepartmentIfMissing(UUID clubId, UUID termId, String name, String description, LocalDate closedOn,
		String closeReason) {
		clubMutationLock.acquire(clubId);
		Optional<Department> existing = departmentRepository.findByClubId(clubId).stream()
			.filter(dept -> dept.getName().equalsIgnoreCase(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Department created = Department.create(clubId, termId, name, description);
		if (closedOn != null) {
			created.close(closedOn, closeReason);
		}
		return departmentRepository.saveAndFlush(created).getId();
	}

	@Override
	@Transactional
	public UUID createCustomRoleIfMissing(UUID clubId, String name, int level, String scopeType, String color,
		List<String> permissionCodes, UUID createdBy) {
		clubMutationLock.acquire(clubId);
		Optional<ClubRole> existing = clubRoleRepository.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.filter(role -> role.getTemplateKey() == null && role.getName().equalsIgnoreCase(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		ClubRole created = clubRoleRepository.saveAndFlush(
			ClubRole.custom(clubId, name, level, ScopeType.valueOf(scopeType), color, createdBy));
		for (String code : permissionCodes.stream().distinct().sorted().toList()) {
			rolePermissionRepository.save(ClubRolePermission.of(created.getId(), code));
		}
		return created.getId();
	}

	@Override
	@Transactional
	public UUID createPermissionGroupIfMissing(UUID clubId, String name, List<String> permissionCodes, UUID createdBy) {
		clubMutationLock.acquire(clubId);
		Optional<PermissionGroup> existing = permissionGroupRepository.findByClubIdAndArchivedAtIsNull(clubId).stream()
			.filter(group -> group.getName().equalsIgnoreCase(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		String encoded = jsonMapper.writeValueAsString(permissionCodes.stream().distinct().sorted().toList());
		return permissionGroupRepository.saveAndFlush(PermissionGroup.create(clubId, name, encoded, createdBy)).getId();
	}

	@Override
	@Transactional
	public void alignFounderPosition(UUID clubId, UUID accountId, UUID termId, LocalDate startOn, LocalDate endOn) {
		clubMutationLock.acquire(clubId);
		positionRepository.findByClubIdAndAccountIdAndRevokedAtIsNull(clubId, accountId).stream()
			.filter(pos -> pos.getRole() == PositionRole.PRESIDENT && Objects.equals(pos.getTermId(), termId))
			.findFirst()
			.ifPresent(pos -> {
				if (!startOn.equals(pos.getStartOn()) || !endOn.equals(pos.getEndOn())) {
					pos.adjustPeriod(startOn, endOn);
					positionRepository.saveAndFlush(pos);
				}
			});
	}

	@Override
	@Transactional
	public boolean assignStandingPositionIfMissing(UUID clubId, UUID accountId, PositionRole templateRole,
		UUID customRoleId, UUID scopeId, UUID termId, LocalDate startOn, LocalDate endOn, UUID assignedBy,
		LocalDate revokedOn, Instant revokedAt, String revokeReason) {
		clubMutationLock.acquire(clubId);
		ClubRole role = resolveRole(clubId, templateRole, customRoleId);
		boolean exists = positionRepository.findByClubIdAndAccountId(clubId, accountId).stream()
			.anyMatch(pos -> Objects.equals(pos.getClubRoleId(), role.getId())
				&& Objects.equals(pos.getScopeId(), scopeId)
				&& Objects.equals(pos.getTermId(), termId));
		if (exists) {
			return false;
		}
		PositionAssignment position = PositionAssignment.assigned(clubId, accountId, role, scopeId, startOn, endOn,
			assignedBy, termId, null);
		snapshots.capture(position, role);
		if (revokedOn != null && revokedAt != null && revokeReason != null) {
			position.revoke(revokedOn, revokedAt, revokeReason);
		}
		positionRepository.saveAndFlush(position);
		return true;
	}

	@Override
	@Transactional
	public boolean assignEventPositionIfMissing(UUID clubId, UUID accountId, PositionRole kind, UUID eventId,
		UUID scopeId, LocalDate startOn, UUID assignedBy, LocalDate finishedOn, Instant finishedAt,
		String finishReason) {
		clubMutationLock.acquire(clubId);
		ClubRole role = resolveRole(clubId, kind, null);
		boolean exists = positionRepository.findByClubIdAndAccountId(clubId, accountId).stream()
			.anyMatch(pos -> Objects.equals(pos.getClubRoleId(), role.getId())
				&& Objects.equals(pos.getScopeId(), scopeId)
				&& Objects.equals(pos.getEventId(), eventId));
		if (exists) {
			return false;
		}
		PositionAssignment position = PositionAssignment.assigned(clubId, accountId, role, scopeId, startOn, null,
			assignedBy, null, eventId);
		snapshots.capture(position, role);
		if (finishedOn != null && finishedAt != null && finishReason != null) {
			position.finishEvent(finishedOn, finishedAt, finishReason);
		}
		positionRepository.saveAndFlush(position);
		return true;
	}

	@Override
	@Transactional
	public boolean assignJudgeIfMissing(UUID clubId, UUID accountId, UUID recruitmentId, LocalDate startOn,
		UUID assignedBy) {
		clubMutationLock.acquire(clubId);
		boolean exists = positionRepository.findByClubIdAndAccountId(clubId, accountId).stream()
			.anyMatch(position -> position.getRole() == PositionRole.JUDGE
				&& Objects.equals(position.getScopeId(), recruitmentId));
		if (exists) {
			return false;
		}
		ClubRole role = resolveRole(clubId, PositionRole.JUDGE, null);
		PositionAssignment position = PositionAssignment.judge(clubId, accountId, role, recruitmentId, startOn, assignedBy);
		snapshots.capture(position, role);
		positionRepository.saveAndFlush(position);
		return true;
	}

	private ClubRole resolveRole(UUID clubId, PositionRole templateRole, UUID customRoleId) {
		if (customRoleId != null) {
			return clubRoleRepository.findByClubIdAndIdIn(clubId, List.of(customRoleId)).stream()
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("Missing custom role: " + customRoleId));
		}
		return clubRoleRepository.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, templateRole)
			.orElseThrow(() -> new IllegalStateException("Missing template role: " + templateRole));
	}

}
