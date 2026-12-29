package com.clubee.server.modules.asset.dto;

import java.util.UUID;

public record UpdateAssetRequest(
		String name,
		String category,
		Long unitValue,
		String location,
		UUID custodianId,
		String note,
		AssetQuantitiesDto quantities,
		String changeNote,
		Long version) {

	public UpdateAssetRequest {
		name = name == null ? "" : name.strip();
		category = category == null ? "" : category.strip();
		location = location == null ? "" : location.strip();
		note = note == null ? "" : note.strip();
		changeNote = changeNote == null ? null : changeNote.strip();
	}

}
