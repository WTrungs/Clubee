package com.clubee.server.modules.asset.dto;

import java.util.List;
import java.util.UUID;

public record AssetSummaryResponse(
		UUID id,
		String name,
		String category,
		AssetQuantitiesDto quantities,
		int total,
		int onLoan,
		int available,
		String location,
		AssetPersonRef custodian,
		List<String> allowedActions) {
}
