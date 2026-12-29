package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.entity.ScopeType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RoleResponse(UUID id, String name, String color, int level, ScopeType scopeType, String templateKey,
		List<String> permissions, int holderCount, boolean heldByMe, PersonName createdBy, Instant createdAt,
		List<String> allowedActions, long version, java.time.LocalDate validFrom, java.time.LocalDate validUntil, boolean scopeEditable, boolean periodEditable) {
}
