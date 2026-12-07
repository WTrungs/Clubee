package com.clubee.server.modules.club.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ClubTransitionRequest(
		@NotNull(message = "{validation.club.action.invalid}")
		@Pattern(regexp = "SUSPEND|REACTIVATE|DISSOLVE", message = "{validation.club.action.invalid}")
		String action,

		@Size(min = 5, max = 500, message = "{validation.club.reason.size}")
		String reason,

		Long version) {

	public ClubTransitionRequest {
		reason = Texts.trimToEmpty(reason);
	}

}
