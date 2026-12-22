package com.clubee.server.modules.asset.dto;

import java.util.List;
import java.util.UUID;

public record ReturnIncidentInput(String resolution, String resolutionNote, List<UUID> photoIds) {

	public ReturnIncidentInput {
		resolution = resolution == null ? "" : resolution.strip();
		resolutionNote = resolutionNote == null ? null : resolutionNote.strip();
		photoIds = photoIds == null ? List.of() : List.copyOf(photoIds);
	}

}
