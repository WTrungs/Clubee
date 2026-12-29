package com.clubee.server.modules.task.dto;

import java.util.List;

public record WorkloadResponse(
		WorkloadScopeResponse scope,
		List<WorkloadRow> rows) {

	public record WorkloadRow(
			TaskPersonRef person,
			String detail,
			boolean onLeave,
			int open,
			int overdue,
			int collaborating) {
	}

}
