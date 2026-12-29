package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PositionResponse(UUID id, PositionRole role, RoleRef roleRef, Scope scope, PersonName holder,
		LocalDate startOn, LocalDate endOn, String status, boolean untilHandover, LocalDate revokedOn,
		String revokeReason, PersonName assignedBy, List<String> allowedActions, long version) {
	public record RoleRef(UUID id, String name, String color, int level, PositionRole templateKey) {
	}
	public record Scope(ScopeType type, UUID id, String name) {
	}
}
