package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.*;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.org.repository.ClubRolePermissionRepository;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class RecruitmentPositionService implements RecruitmentPositionRecorder {
    private final OrgMutationAccess access;
    private final PermissionAuthority authority;
    private final MembershipQuery memberships;
    private final ClubRoleRepository roles;
    private final ClubRolePermissionRepository permissions;
    private final PositionAssignmentRepository positions;
    private final RecruitmentRoleSource source;
    private final PositionSnapshots snapshots;
    private final PositionQueryService queries;
    private final PositionJournal journal;
    private final Clock clock;

    @Override
    @Transactional
    public void grant(UUID clubId, UUID actorId, UUID accountId, UUID recruitmentId) {
        var grants = access.require(clubId, actorId, "REC-06");
        var scope = source.findScope(clubId, recruitmentId).filter(RecruitmentRoleSource.Scope::open)
            .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TRANSITION));
        if (!source.assigned(clubId, recruitmentId, accountId)
                || memberships.findCurrent(clubId, accountId).map(member -> member.status() != MemberStatus.ACTIVE).orElse(true)) {
            throw new BusinessException(ErrorCode.VALIDATION).withFieldError("judgeIds", "validation.position.person");
        }
        var role = roles.findByClubIdAndTemplateKeyAndArchivedAtIsNull(clubId, PositionRole.JUDGE)
            .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
        authority.requireLower(role.getLevel(), authority.require(clubId, actorId, "REC-06", "CLUB", clubId));
        var codes = permissions.findByRoleIdIn(List.of(role.getId())).stream().map(item -> item.getPermissionCode()).toList();
        if (!grants.roleIdsByPermission().keySet().containsAll(codes)) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (positions.findByClubIdAndAccountId(clubId, accountId).stream().anyMatch(position -> position.getRole() == PositionRole.JUDGE
                && recruitmentId.equals(position.getScopeId()) && position.getRevokedAt() == null)) return;
        var position = PositionAssignment.judge(clubId, accountId, role, scope.id(), LocalDate.now(clock), actorId);
        snapshots.capture(position, role);
        positions.saveAndFlush(position);
        var response = queries.response(position, actorId, false);
        journal.record(position, actorId, "GRANT_ROLE", position.getStartOn(), null, response, null);
        journal.notifyChange(position, actorId, "GRANT_ROLE", position.getStartOn(), response);
    }

    @Override
    @Transactional
    public void revoke(UUID clubId, UUID actorId, UUID accountId, UUID recruitmentId, String reason) {
        access.require(clubId, actorId, "REC-06");
        var matching = positions.findByClubIdAndAccountId(clubId, accountId).stream()
            .filter(position -> position.getRole() == PositionRole.JUDGE && recruitmentId.equals(position.getScopeId())
                && position.getRevokedAt() == null).toList();
        if (!matching.isEmpty()) {
            int actorLevel = authority.require(clubId, actorId, "REC-06", "CLUB", clubId);
            var activeRoles = roles.findByClubIdAndArchivedAtIsNull(clubId);
            Set<UUID> held = positions.findByClubIdAndAccountId(clubId, accountId).stream()
                .filter(position -> !"ENDED".equals(queries.lifecycleStatus(position)))
                .filter(position -> position.getScopeType() == com.clubee.server.modules.org.entity.ScopeType.CLUB
                    || position.getScopeType() == com.clubee.server.modules.org.entity.ScopeType.RECRUITMENT
                        && recruitmentId.equals(position.getScopeId()))
                .map(PositionAssignment::getClubRoleId).collect(java.util.stream.Collectors.toSet());
            int targetLevel = activeRoles.stream().filter(role -> held.contains(role.getId()))
                .mapToInt(role -> role.getLevel()).min().orElse(Integer.MAX_VALUE);
            for (var position : matching) {
                var role = activeRoles.stream().filter(item -> item.getId().equals(position.getClubRoleId())).findFirst()
                    .orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
                boolean allowed = actorId.equals(accountId) ? role.getLevel() > targetLevel
                    : Math.min(role.getLevel(), targetLevel) > actorLevel;
                if (!allowed) throw new BusinessException(ErrorCode.LEVEL_TOO_HIGH);
            }
        }
        finishMatching(clubId, actorId, recruitmentId, accountId, reason);
    }

    @Override
    @Transactional
    public void finish(UUID clubId, UUID actorId, UUID recruitmentId, String reason) {
        access.require(clubId, actorId, "REC-03");
        finishMatching(clubId, actorId, recruitmentId, null, reason);
    }

    private void finishMatching(UUID clubId, UUID actorId, UUID recruitmentId, UUID accountId, String reason) {
        for (var position : positions.findByClubId(clubId)) {
            if (position.getRole() != PositionRole.JUDGE || !recruitmentId.equals(position.getScopeId())
                    || position.getRevokedAt() != null || accountId != null && !accountId.equals(position.getAccountId())) continue;
            var before = queries.response(position, actorId, false);
            position.finishRecruitment(LocalDate.now(clock), Instant.now(clock), reason);
            positions.saveAndFlush(position);
            var after = queries.response(position, actorId, false);
            journal.record(position, actorId, "REVOKE_ROLE", LocalDate.now(clock), before, after, reason);
            journal.notifyChange(position, actorId, "REVOKE_ROLE", LocalDate.now(clock), after);
        }
    }
}
