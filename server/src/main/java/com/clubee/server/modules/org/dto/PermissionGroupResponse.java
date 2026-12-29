package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PermissionGroupResponse(UUID id, String name, List<String> permissions, PersonName createdBy,
		Instant createdAt, List<String> allowedActions, List<String> usableCodes, long version) {
}
