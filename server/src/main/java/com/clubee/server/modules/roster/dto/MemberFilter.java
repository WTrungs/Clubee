package com.clubee.server.modules.roster.dto;

import java.util.List;

public record MemberFilter(String keyword, List<String> statuses, String departmentId, String role, String joinYear) {

	public MemberFilter {
		statuses = statuses == null ? List.of() : List.copyOf(statuses);
	}

}
