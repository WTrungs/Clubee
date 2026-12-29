package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPositions;
import java.util.OptionalInt;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberRanks {

	private final StandingPositions positions;

	OptionalInt levelOf(RosterViewer viewer, UUID accountId) {
		return positions.levelOf(viewer.clubId(), accountId);
	}

	boolean outranks(RosterViewer viewer, Permission permission, OptionalInt level) {
		OptionalInt authority = positions.authorityOf(viewer.clubId(), viewer.accountId(), permission);
		return authority.isPresent() && (level.isEmpty() || level.getAsInt() > authority.getAsInt());
	}

	void requireOutranks(RosterViewer viewer, Permission permission, UUID accountId, String detailKey) {
		if (!outranks(viewer, permission, levelOf(viewer, accountId))) {
			throw new BusinessException(ErrorCode.LEVEL_TOO_HIGH).withDetail(detailKey,
				positions.authorityOf(viewer.clubId(), viewer.accountId(), permission).orElse(0));
		}
	}

}
