package com.clubee.server.modules.contribution.service;

import com.clubee.server.modules.contribution.dto.ContributionMemberRowResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.SourceTotalResponse;
import java.util.List;

record MemberTotal(PersonRefResponse person, String departmentName, long total, List<SourceTotalResponse> bySource) {

	ContributionMemberRowResponse toResponse() {
		return new ContributionMemberRowResponse(person, departmentName, total, bySource);
	}

}
