package com.clubee.server.modules.asset.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AssetIncidentResponse(
		UUID id,
		AssetRefResponse asset,
		UUID loanId,
		AssetPersonRef borrower,
		String kind,
		int quantity,
		String description,
		List<String> photoUrls,
		String resolution,
		String resolutionNote,
		AssetPersonRef reportedBy,
		Instant reportedAt) {
}
