package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.api.ScopedPermissionQuery;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PermissionAuthority {
	private final ScopedPermissionQuery permissions;
	private final ClubRoleRepository roles;

	int require(UUID clubId, UUID actorId, String code, String scopeType, UUID scopeId) {
		var grants = permissions.permissionsOf(clubId, actorId, scopeType, scopeId);
		if (grants.status() != ClubPermissionResult.Status.RESOLVED
				|| !grants.roleIdsByPermission().containsKey(code)) throw new BusinessException(ErrorCode.FORBIDDEN);
		var sources = grants.roleIdsByPermission().get(code);
		var active = roles.findByClubIdAndIdInAndArchivedAtIsNull(clubId, sources);
		if (active.size() != sources.size()) throw new BusinessException(ErrorCode.FORBIDDEN);
		return active.stream().mapToInt(role -> role.getLevel()).min().orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
	}

	void requireLower(int level, int authority) {
		if (level <= authority) throw new BusinessException(ErrorCode.LEVEL_TOO_HIGH);
	}
}
