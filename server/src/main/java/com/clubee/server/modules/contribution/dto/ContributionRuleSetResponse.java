package com.clubee.server.modules.contribution.dto;

import java.time.Instant;
import java.util.UUID;

public record ContributionRuleSetResponse(UUID id, Instant effectiveFrom, PersonRefResponse createdBy,
	ContributionRulesResponse rules) {
}
