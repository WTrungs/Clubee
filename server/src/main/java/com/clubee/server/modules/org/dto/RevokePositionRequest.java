package com.clubee.server.modules.org.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record RevokePositionRequest(@NotNull(message = "{validation.position.reason}")
	@Size(min = 5, max = 500, message = "{validation.position.reason}") String reason,
	@NotNull(message = "{validation.position.dates}") LocalDate handoverOn,
	@NotNull(message = "{validation.version.required}") Long version) {
	public RevokePositionRequest {
		reason = reason == null ? null : reason.trim();
	}
}
