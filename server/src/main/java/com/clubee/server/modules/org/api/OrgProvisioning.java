package com.clubee.server.modules.org.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface OrgProvisioning {

	UUID createDepartmentIfMissing(UUID clubId, UUID termId, String name, String description, LocalDate closedOn,
		String closeReason);

	UUID createCustomRoleIfMissing(UUID clubId, String name, int level, String scopeType, String color,
		List<String> permissionCodes, UUID createdBy);

	UUID createPermissionGroupIfMissing(UUID clubId, String name, List<String> permissionCodes, UUID createdBy);

	void alignFounderPosition(UUID clubId, UUID accountId, UUID termId, LocalDate startOn, LocalDate endOn);

	boolean assignStandingPositionIfMissing(UUID clubId, UUID accountId, PositionRole templateRole, UUID customRoleId,
		UUID scopeId, UUID termId, LocalDate startOn, LocalDate endOn, UUID assignedBy, LocalDate revokedOn,
		Instant revokedAt, String revokeReason);

	boolean assignEventPositionIfMissing(UUID clubId, UUID accountId, PositionRole kind, UUID eventId, UUID scopeId,
		LocalDate startOn, UUID assignedBy, LocalDate finishedOn, Instant finishedAt, String finishReason);

	boolean assignJudgeIfMissing(UUID clubId, UUID accountId, UUID recruitmentId, LocalDate startOn, UUID assignedBy);

}
