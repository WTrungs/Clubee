package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.DepartmentStatus;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class RoleHolderService {
	private final PositionAssignmentRepository positions;
	private final DepartmentRepository departments;
	private final MembershipQuery memberships;
	private final TermApi terms;
	private final EventRoleHolderQuery eventHolders;
	private final com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;
	private final Clock clock;

	record Holders(Map<UUID, Set<UUID>> listed, Map<UUID, Set<UUID>> effective) {
	}

	@Transactional(readOnly = true)
	Holders find(UUID clubId, List<ClubRole> roles) {
		Map<UUID, Set<UUID>> listed = new HashMap<>();
		Map<UUID, Set<UUID>> effective = new HashMap<>();
		Map<UUID, ClubRole> byId = roles.stream().collect(Collectors.toMap(ClubRole::getId, Function.identity()));
		LocalDate today = LocalDate.now(clock);
		var current = terms.findCurrent(clubId);
		if (current.isPresent()) {
			var term = current.get();
			if (!clubId.equals(term.clubId()) || !TermStatus.CURRENT.contains(term.status())
					|| term.startOn().isAfter(today) || term.endOn().isBefore(term.startOn())) {
				throw new BusinessException(ErrorCode.FORBIDDEN);
			}
			Set<UUID> active = memberships.findActiveByClub(clubId).stream()
				.map(MembershipView::accountId).collect(Collectors.toSet());
			var candidates = positions.findByClubId(clubId).stream()
				.filter(position -> position.getRole().isStanding() && active.contains(position.getAccountId()))
				.toList();
			var departmentIds = candidates.stream().filter(position -> position.getScopeType() == ScopeType.DEPARTMENT)
				.map(position -> position.getScopeId()).distinct().toList();
			var departmentMap = departments.findByClubIdAndIdIn(clubId, departmentIds).stream()
				.collect(Collectors.toMap(department -> department.getId(), Function.identity()));
			for (var position : candidates) {
				if (position.getTermId() != null && !term.id().equals(position.getTermId())) continue;
				var role = byId.get(position.getClubRoleId());
				if (role == null) {
					continue;
				}
				var end = position.getEndOn();
				if (end == null || end.isBefore(position.getStartOn())) {
					throw new BusinessException(ErrorCode.FORBIDDEN);
				}
				if (position.getRevokedAt() != null && position.getRevokedOn() == null) {
					if (!end.isBefore(today)) {
						throw new BusinessException(ErrorCode.FORBIDDEN);
					}
					continue;
				}
				if (!StandingPositionPeriod.consistent(position, term)) throw new BusinessException(ErrorCode.FORBIDDEN);
				if (position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today)
						|| position.getRevokedOn().isBefore(position.getStartOn()))) continue;
				if (end.isBefore(today) && !end.equals(term.endOn())) {
					continue;
				}
				if (position.getStartOn().isBefore(term.startOn()) || end.isAfter(term.endOn())
						|| role.getScopeType() != position.getScopeType()
						|| (role.getTemplateKey() == null ? position.getRole() != PositionRole.CUSTOM
							: role.getTemplateKey() != position.getRole())) {
					throw new BusinessException(ErrorCode.FORBIDDEN);
				}
				if (position.getScopeType() == ScopeType.DEPARTMENT) {
					var department = departmentMap.get(position.getScopeId());
					if (department == null) {
						throw new BusinessException(ErrorCode.FORBIDDEN);
					}
					if (department.getStatus() == DepartmentStatus.CLOSED) {
						continue;
					}
					if (!term.id().equals(department.getTermId())) {
						throw new BusinessException(ErrorCode.FORBIDDEN);
					}
				} else if (position.getScopeType() != ScopeType.CLUB || !clubId.equals(position.getScopeId())) {
					throw new BusinessException(ErrorCode.FORBIDDEN);
				}
				listed.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
				if (role.effectiveOn(today) && StandingPositionPeriod.effective(position, term, today)) {
					effective.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
				}
			}
		}
		for (var position : positions.findByClubId(clubId)) {
			if (position.getRole() != PositionRole.EVENT_CUSTOM || position.getEndOn() == null || position.getEndOn().isBefore(today)
				|| position.getRevokedOn() != null && (position.getRevokedOn().isBefore(today) || position.getRevokedOn().isBefore(position.getStartOn()))) continue;
			var role = byId.get(position.getClubRoleId());
			if (role == null) continue;
			if (role.getTemplateKey() != null || role.getScopeType() != position.getScopeType()) throw new BusinessException(ErrorCode.FORBIDDEN);
			if (!eventHolders.eligibleAccounts(clubId, position.getScopeType().name(), position.getScopeId()).contains(position.getAccountId())) continue;
			listed.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
			if (role.effectiveOn(today) && !position.getStartOn().isAfter(today)) effective.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
		}
        for (var position : positions.findByClubId(clubId)) {
            if (!RecruitmentPositionPeriod.listed(position, today)
                    || !recruitment.assigned(clubId, position.getScopeId(), position.getAccountId())
                    || memberships.findCurrent(clubId, position.getAccountId()).map(member -> member.status() != com.clubee.server.modules.member.api.MemberStatus.ACTIVE).orElse(true)) continue;
            var role = byId.get(position.getClubRoleId());
            if (role == null || role.getTemplateKey() != PositionRole.JUDGE || role.getScopeType() != ScopeType.RECRUITMENT) continue;
            listed.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
            if (role.effectiveOn(today) && RecruitmentPositionPeriod.effective(position, today)) effective.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(position.getAccountId());
        }
		for (var holder : eventHolders.findByClub(clubId)) {
			roles.stream().filter(role -> role.getTemplateKey() == holder.role()).forEach(role -> {
				listed.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(holder.accountId());
				if (role.effectiveOn(today)) effective.computeIfAbsent(role.getId(), ignored -> new HashSet<>()).add(holder.accountId());
			});
		}
		return new Holders(listed, effective);
	}
}
