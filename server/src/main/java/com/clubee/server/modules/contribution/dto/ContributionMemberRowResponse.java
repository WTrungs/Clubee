package com.clubee.server.modules.contribution.dto;

import java.util.List;

public record ContributionMemberRowResponse(PersonRefResponse person, String departmentName, long total,
	List<SourceTotalResponse> bySource) {
}
