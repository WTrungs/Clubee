package com.clubee.server.modules.org.service;

import com.clubee.server.modules.org.entity.PositionAssignment;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class RoleScopePolicy {
	static boolean hasPendingAssignment(List<PositionAssignment> positions, UUID roleId, LocalDate today) {
		return positions.stream().anyMatch(position -> roleId.equals(position.getClubRoleId()) && pending(position, today));
	}

	private static boolean pending(PositionAssignment position, LocalDate today) {
		if (position.getRevokedAt() != null) {
			return position.getRole().isStanding() && position.getRevokedOn() != null
				&& !position.getRevokedOn().isBefore(today)
				&& !position.getRevokedOn().isBefore(position.getStartOn());
		}
		return position.getEndOn() == null || !position.getEndOn().isBefore(today);
	}

	private RoleScopePolicy() {
	}
}
