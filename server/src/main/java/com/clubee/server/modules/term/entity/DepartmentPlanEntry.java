package com.clubee.server.modules.term.entity;

import java.util.UUID;

public record DepartmentPlanEntry(String id, UUID departmentId, String name, String description, boolean dropped) {

	public static DepartmentPlanEntry kept(UUID departmentId) {
		return new DepartmentPlanEntry("pe-" + departmentId, departmentId, null, null, false);
	}

}
