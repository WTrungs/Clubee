package com.clubee.server.modules.asset.dto;

import java.util.List;
import java.util.UUID;

public record CreateIncidentRequest(
		String kind,
		Integer quantity,
		String description,
		String resolution,
		String resolutionNote,
		List<UUID> photoIds) {

	public CreateIncidentRequest {
		kind = kind == null ? "" : kind.strip();
		description = description == null ? "" : description.strip();
		resolution = resolution == null ? "" : resolution.strip();
		resolutionNote = resolutionNote == null ? null : resolutionNote.strip();
		photoIds = photoIds == null ? List.of() : List.copyOf(photoIds);
	}

}
