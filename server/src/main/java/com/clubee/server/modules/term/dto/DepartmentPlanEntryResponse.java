package com.clubee.server.modules.term.dto;

import java.util.UUID;

public record DepartmentPlanEntryResponse(String id, UUID departmentId, String name, String description,
		boolean dropped, String currentName, int memberCount, String dropBlockedReason) {
}
