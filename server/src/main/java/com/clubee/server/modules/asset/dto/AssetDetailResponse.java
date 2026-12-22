package com.clubee.server.modules.asset.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AssetDetailResponse(
		UUID id,
		String name,
		String category,
		AssetQuantitiesDto quantities,
		int total,
		int onLoan,
		int available,
		String location,
		AssetPersonRef custodian,
		List<String> allowedActions,
		Long unitValue,
		Long totalValue,
		String note,
		Instant createdAt,
		Instant updatedAt,
		List<AssetHistoryEntryResponse> history,
		long version) {
}
