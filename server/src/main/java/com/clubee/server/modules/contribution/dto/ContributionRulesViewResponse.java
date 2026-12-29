package com.clubee.server.modules.contribution.dto;

import java.util.List;

public record ContributionRulesViewResponse(ContributionRulesResponse rules, ContributionRuleSetResponse current,
	List<ContributionRuleSetResponse> history, List<String> allowedActions, long version) {
}
