package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ClubPermissionResult.Status;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.ClubRolePermission;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClubPermissionService implements ClubPermissionQuery {

	private final MembershipQuery memberships;
	private final TermApi terms;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;
	private final ClubRolePermissionRepository permissions;
	private final ClubPermissionEvaluator evaluator;
	private final Clock clock;

	ClubPermissionService(MembershipQuery memberships, TermApi terms, PositionAssignmentRepository positions,
		ClubRoleRepository roles, ClubRolePermissionRepository permissions, PermissionCatalog catalog, Clock clock) {
		this.memberships = memberships;
		this.terms = terms;
		this.positions = positions;
		this.roles = roles;
		this.permissions = permissions;
		this.evaluator = new ClubPermissionEvaluator(catalog);
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public ClubPermissionResult permissionsOf(UUID clubId, UUID accountId) {
		if (memberships.findCurrent(clubId, accountId).map(MembershipView::status).orElse(null) != MemberStatus.ACTIVE) {
			return ClubPermissionEvaluator.empty(Status.RESOLVED);
		}
		return evaluator.evaluate(clubId, terms.findCurrent(clubId).orElse(null), LocalDate.now(clock),
			new ClubPermissionEvaluator.Source() {

				@Override
				public List<PositionAssignment> positions(UUID club) {
					return positions.findByClubIdAndAccountId(club, accountId);
				}

				@Override
				public List<ClubRole> roles(UUID club, Set<UUID> roleIds) {
					return roles.findByClubIdAndIdIn(club, roleIds);
				}

				@Override
				public List<ClubRolePermission> permissions(Set<UUID> roleIds) {
					return permissions.findByRoleIdIn(roleIds);
				}

			});
	}

}
