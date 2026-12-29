package com.clubee.server.modules.org.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PermissionGroupRequest(
	@NotNull(message = "{validation.role.name}") @Size(min = 2, max = 50, message = "{validation.role.name}") String name,
	@NotNull(message = "{validation.role.permissions}") @Size(min = 1, message = "{validation.group.permissions}") List<@NotNull(message = "{validation.role.permissions}") String> permissions,
	Long version) {
	public PermissionGroupRequest {
		name = name == null ? null : name.trim();
	}
}
