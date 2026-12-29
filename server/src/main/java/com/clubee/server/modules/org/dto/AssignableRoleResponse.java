package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.util.UUID;

public record AssignableRoleResponse(UUID roleId, PositionRole kind, String name, String color, int level, ScopeType scopeType,
		java.util.List<com.clubee.server.modules.org.api.EventRoleScope> scopes) {
	public AssignableRoleResponse(UUID roleId, PositionRole kind, String name, String color, int level, ScopeType scopeType) {
		this(roleId, kind, name, color, level, scopeType, java.util.List.of());
	}
	@com.fasterxml.jackson.annotation.JsonProperty("allowedActions")
	public java.util.List<String> allowedActions() {
		return java.util.List.of("ASSIGN");
	}
}
