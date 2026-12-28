package com.clubee.server.modules.recruitment.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.club.api.ClubSnapshot;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentGate {
    private static final String SCOPE = "RECRUITMENT";

    private final MembershipQuery memberships;
    private final ClubPermissionQuery permissions;
    private final ScopedPermissionQuery scoped;
    private final ClubQuery clubs;
    private final ClubMutationLock locks;

    void enter(UUID clubId, UUID actorId) {
        if (!isMember(clubId, actorId)) throw new BusinessException(ErrorCode.NOT_A_MEMBER);
    }

    void read(UUID clubId, UUID actorId, Permission permission, String detailKey) {
        enter(clubId, actorId);
        require(clubId, actorId, permission, detailKey);
    }

    void write(UUID clubId, UUID actorId, Permission permission, String detailKey) {
        locks.acquire(clubId);
        enter(clubId, actorId);
        requireWritable(clubId);
        require(clubId, actorId, permission, detailKey);
    }

    void requireWritable(UUID clubId) {
        if (dissolved(clubId)) throw new BusinessException(ErrorCode.CLUB_DISSOLVED);
    }

    boolean isMember(UUID clubId, UUID accountId) {
        return memberships.findCurrent(clubId, accountId).filter(MembershipView::canAccessClub).isPresent();
    }

    boolean dissolved(UUID clubId) {
        return clubs.find(clubId).map(ClubSnapshot::dissolved).orElse(true);
    }

    Set<Permission> grantsOf(UUID clubId, UUID actorId) {
        var grants = codesOf(permissions.permissionsOf(clubId, actorId));
        if (dissolved(clubId)) grants.removeIf(permission -> permission.action() != Permission.Action.VIEW);
        return grants;
    }

    boolean canView(UUID clubId, UUID actorId, UUID recruitmentId) {
        return codesOf(scoped.permissionsOf(clubId, actorId, SCOPE, recruitmentId)).contains(Permission.REC_01);
    }

    static void requireVersion(Long expected, long actual, String detailKey) {
        if (expected == null || expected != actual) throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
    }

    private void require(UUID clubId, UUID actorId, Permission permission, String detailKey) {
        if (!grantsOf(clubId, actorId).contains(permission)) throw new BusinessException(ErrorCode.FORBIDDEN).withDetail(detailKey);
    }

    private static Set<Permission> codesOf(ClubPermissionResult result) {
        var codes = EnumSet.noneOf(Permission.class);
        if (result == null || result.status() != ClubPermissionResult.Status.RESOLVED) return codes;
        addAll(codes, result.roleIdsByPermission().keySet());
        return codes;
    }

    private static void addAll(Set<Permission> target, Collection<String> codes) {
        codes.forEach(code -> Permission.fromCode(code).ifPresent(target::add));
    }
}
