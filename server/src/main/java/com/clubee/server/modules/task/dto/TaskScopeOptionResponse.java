package com.clubee.server.modules.task.dto;

import java.util.List;
import java.util.UUID;

public record TaskScopeOptionResponse(
		String type,
		UUID id,
		String name,
		UUID eventId,
		String eventName,
		int overloadThreshold,
		List<ScopeMemberOption> members) {

	public record ScopeMemberOption(UUID id, String fullName, String departmentName, int openTaskCount) {
	}

}
