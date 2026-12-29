package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.util.List;
import java.util.UUID;

public record EffectivePermissionsResponse(PersonName member, List<Role> roles, List<Grant> permissions) {
	public record Role(UUID id, String name, String color, int level, String scopeType, String scopeName) {
	}
	public record Grant(String code, List<UUID> roleIds) {
	}
}
