package com.clubee.server.modules.org.service;

import com.clubee.server.modules.member.api.MembershipBlockerSource;
import com.clubee.server.modules.member.api.MembershipOrgContext;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.repository.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipOrgContextService implements MembershipOrgContext, MembershipBlockerSource {
    private final ClubAccess access;
    private final ScopedPermissionQuery permissions;
    private final ClubRoleRepository roles;
    private final PositionAssignmentRepository positions;
    private final DepartmentRepository departments;
    private final RoleHolderService holders;
    private final PositionQueryService queries;
    private final PermissionAuthority authority;
    private final com.clubee.server.modules.member.api.MembershipEventParticipation participation;

    @Override
    public Access inspect(UUID clubId, UUID viewerId, UUID accountId, UUID departmentId) {
        var grants = permissions.permissionsOf(clubId, viewerId, "CLUB", clubId);
        var codes = grants.roleIdsByPermission().keySet();
        boolean manage = codes.contains("MEM-07");
        var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
        var effective = holders.find(clubId, activeRoles).effective();
        int target = activeRoles.stream().filter(role -> effective.getOrDefault(role.getId(), Set.of()).contains(accountId))
            .mapToInt(ClubRole::getLevel).min().orElse(Integer.MAX_VALUE);
        int actor = manage ? authority.require(clubId, viewerId, "MEM-07", "CLUB", clubId) : Integer.MAX_VALUE;
        var titles = access.accessOf(clubId, accountId).positionTitles();
        boolean contact = codes.contains("MEM-04") || departmentId != null
            && permissions.permissionsOf(clubId, viewerId, "DEPARTMENT", departmentId).roleIdsByPermission().containsKey("MEM-04");
        var department = departmentId == null ? null : departments.findByIdAndClubId(departmentId, clubId)
            .map(item -> new Department(item.getId(), item.getName())).orElse(null);
        return new Access(manage, codes.contains("MEM-05"), actor < target, codes.contains("MEM-11"), contact, titles, department);
    }

    @Override
    public Set<UUID> leaveManagers(UUID clubId) {
        return access.holdersOf(clubId, Permission.MEM_05, AccessScope.club());
    }

    @Override
    public List<LeaveBlocker> leaveBlockers(UUID clubId, UUID accountId) {
        return positions.findByClubIdAndAccountId(clubId, accountId).stream()
            .filter(position -> position.getRole().isStanding() && !"ENDED".equals(queries.status(position)))
            .map(position -> new LeaveBlocker("HOLDS_STANDING_POSITION", "Đang giữ chức vụ thường trực: "
                + queries.response(position, accountId, false).roleRef().name())).toList();
    }

    @Override
    public List<Blocker> resignBlockers(UUID clubId, UUID accountId) {
        var result = new ArrayList<>(positions.findByClubIdAndAccountId(clubId, accountId).stream()
            .filter(position -> !"ENDED".equals(queries.status(position)))
            .map(position -> new Blocker("POSITION", position.getId(), clubId, queries.response(position, accountId, false).roleRef().name())).toList());
        for (var event : participation.coHostedEvents(clubId, accountId)) {
            positions.findByClubIdAndAccountId(event.hostClubId(), accountId).stream()
                .filter(position -> position.getRole() == PositionRole.SUBCOMMITTEE_LEAD && event.subcommitteeIds().contains(position.getScopeId())
                    && !"ENDED".equals(queries.status(position)))
                .map(position -> new Blocker("POSITION", position.getId(), event.hostClubId(), queries.response(position, accountId, false).roleRef().name()))
                .forEach(result::add);
        }
        return List.copyOf(result);
    }
}
