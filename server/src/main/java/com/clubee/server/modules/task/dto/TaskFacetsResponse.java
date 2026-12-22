package com.clubee.server.modules.task.dto;

import java.util.List;
import java.util.UUID;

public record TaskFacetsResponse(
		List<ClubFacetItem> clubs,
		List<EventFacetItem> events) {

	public record ClubFacetItem(UUID id, String name) {
	}

	public record EventFacetItem(UUID id, String name, String clubName) {
	}

}
