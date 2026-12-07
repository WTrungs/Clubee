package com.clubee.server.modules.club.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateClubRequest(
		@NotNull(message = "{validation.club.name.size}")
		@Size(min = 3, max = 100, message = "{validation.club.name.size}")
		String name,

		@NotNull(message = "{validation.club.shortName.size}")
		@Size(min = 2, max = 10, message = "{validation.club.shortName.size}")
		String shortName,

		@NotNull(message = "{validation.club.field.size}")
		@Size(min = 2, max = 50, message = "{validation.club.field.size}")
		String field,

		@NotNull(message = "{validation.club.description.size}")
		@Size(min = 10, max = 1000, message = "{validation.club.description.size}")
		String description) {

	public CreateClubRequest {
		name = Texts.trim(name);
		shortName = Texts.trim(shortName);
		field = Texts.trim(field);
		description = Texts.trim(description);
	}

}
