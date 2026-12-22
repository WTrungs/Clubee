package com.clubee.server.modules.contribution.dto;

import java.util.Map;

public record UpdateContributionRulesRequest(Rules rules, Long version) {

	public record Rules(Map<String, Object> attendance, Object taskDone, Object taskLatePenalty,
		Map<String, Object> eventRoles) {
	}

}
