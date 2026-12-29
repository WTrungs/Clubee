package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

final class DepartmentRoles {

	private static final Set<PositionRole> LEADS = EnumSet.of(PositionRole.DEPARTMENT_HEAD,
		PositionRole.DEPARTMENT_VICE_HEAD);

	private DepartmentRoles() {
	}

	static Optional<Set<UUID>> effective(UUID departmentId, UUID mainDepartmentId,
		Collection<PositionAssignment> positions, TermView term, Map<UUID, ClubRole> roles, LocalDate today) {
		Set<UUID> effective = new HashSet<>();
		for (PositionAssignment position : positions) {
			if (position.getScopeType() != ScopeType.DEPARTMENT || !departmentId.equals(position.getScopeId())) {
				continue;
			}
			if (position.getTermId() != null && !term.id().equals(position.getTermId())) {
				continue;
			}
			if (!StandingPositionPeriod.consistent(position, term)) {
				return Optional.empty();
			}
			if (!StandingPositionPeriod.effective(position, term, today)) {
				continue;
			}
			ClubRole role = roles.get(position.getClubRoleId());
			if (role == null || role.getScopeType() != ScopeType.DEPARTMENT || !matches(role, position)) {
				return Optional.empty();
			}
			if (!LEADS.contains(position.getRole()) || departmentId.equals(mainDepartmentId)) {
				effective.add(role.getId());
			}
		}
		return Optional.of(effective);
	}

	private static boolean matches(ClubRole role, PositionAssignment position) {
		return role.getTemplateKey() == null ? position.getRole() == PositionRole.CUSTOM
			: role.getTemplateKey() == position.getRole();
	}

}
