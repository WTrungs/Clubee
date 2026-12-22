package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import java.util.UUID;

public record AssignableRoleResponse(UUID roleId, PositionRole kind, String name, String color, int level, ScopeType scopeType) {
}
