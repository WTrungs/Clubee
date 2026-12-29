package com.clubee.server.modules.asset.dto;

import java.util.UUID;

public record CreateAssetRequest(
		String name,
		String category,
		Long unitValue,
		String location,
		UUID custodianId,
		String note,
		AssetQuantitiesDto quantities) {

	public CreateAssetRequest {
		name = name == null ? "" : name.strip();
		category = category == null ? "" : category.strip();
		location = location == null ? "" : location.strip();
		note = note == null ? "" : note.strip();
	}

}
