package com.clubee.server.modules.org.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.time.LocalDate;

public record CreateRoleRequest(
	@NotNull(message = "{validation.role.name}") @Size(min = 2, max = 50, message = "{validation.role.name}") String name,
	@NotNull(message = "{validation.role.color}") @Pattern(regexp = "navy|blue|teal|green|amber|orange|rose|violet|slate", message = "{validation.role.color}") String color,
	@NotNull(message = "{validation.role.level}") @Min(value = 1, message = "{validation.role.level}") @Max(value = 9, message = "{validation.role.level}") Integer level,
	@NotNull(message = "{validation.role.scope}") @Pattern(regexp = "CLUB|DEPARTMENT|EVENT|SUBCOMMITTEE|RECRUITMENT", message = "{validation.role.scope}") String scopeType,
	@NotNull(message = "{validation.role.permissions}") List<@NotNull(message = "{validation.role.permissions}") String> permissions, LocalDate validFrom, LocalDate validUntil) {

	public CreateRoleRequest(String name, String color, Integer level, String scopeType, List<String> permissions) {
		this(name, color, level, scopeType, permissions, null, null);
	}

	public CreateRoleRequest {
		name = name == null ? null : name.trim();
	}
}
