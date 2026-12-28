package com.clubee.server.modules.roster.dto;

import java.util.List;
import java.util.UUID;

public record MemberFacetsResponse(List<DepartmentFacet> departments, List<Integer> joinYears) {

	public record DepartmentFacet(UUID id, String name, boolean closed) {
	}

}
