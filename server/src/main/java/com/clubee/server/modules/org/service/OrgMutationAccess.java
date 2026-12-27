package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class OrgMutationAccess {
	private final ClubMutationLock locks;
	private final MembershipQuery memberships;
	private final ClubPermissionQuery permissions;

	ClubPermissionResult require(UUID clubId, UUID actorId, String code) {
		locks.acquire(clubId);
		if (memberships.findCurrent(clubId, actorId).map(member -> member.status()).orElse(null) != MemberStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		return read(clubId, actorId, code);
	}

	void scoped(UUID clubId, UUID actorId) {
		locks.acquire(clubId);
		if (!memberships.findCurrent(clubId, actorId).map(member -> member.status() == MemberStatus.ACTIVE).orElse(false)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
	}

	ClubPermissionResult read(UUID clubId, UUID actorId, String code) {
		if (!memberships.findCurrent(clubId, actorId).map(member -> member.canAccessClub()).orElse(false)) {
			throw new BusinessException(ErrorCode.NOT_A_MEMBER);
		}
		var result = permissions.permissionsOf(clubId, actorId);
		if (result.status() != ClubPermissionResult.Status.RESOLVED || !result.roleIdsByPermission().containsKey(code)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		return result;
	}

	static void version(Long requested, long current) {
		if (!java.util.Objects.equals(requested, current)) throw new BusinessException(ErrorCode.VERSION_CONFLICT);
	}
}
