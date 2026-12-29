package com.clubee.server.modules.contribution.dto;

import com.clubee.server.modules.contribution.entity.ContributionSource;
import java.time.Instant;
import java.util.UUID;

public record ContributionRecordResponse(UUID id, PersonRefResponse person, ContributionSource source,
	ContributionRefResponse ref, String refLabel, String detail, int points, Instant at, PersonRefResponse adjustedBy,
	String reason) {
}
