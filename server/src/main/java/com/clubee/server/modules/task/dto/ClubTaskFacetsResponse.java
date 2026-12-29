package com.clubee.server.modules.task.dto;

import java.util.List;
import java.util.UUID;

public record ClubTaskFacetsResponse(
		List<FacetOption> departments,
		List<TaskPersonRef> people,
		List<FacetOption> events) {

	public record FacetOption(UUID id, String name) {
	}

}
