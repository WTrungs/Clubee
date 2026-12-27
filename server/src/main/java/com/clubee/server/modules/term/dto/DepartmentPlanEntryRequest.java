package com.clubee.server.modules.term.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record DepartmentPlanEntryRequest(String id, UUID departmentId, String name, String description,
		@NotNull(message = "{validation.term.plan.dropped}") Boolean dropped) {

	public DepartmentPlanEntryRequest {
		name = name == null ? "" : name.trim();
		description = description == null ? "" : description.trim();
	}

}
