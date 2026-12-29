package com.clubee.server.modules.org.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record CreatePositionRequest(@NotNull(message = "{validation.position.person}") UUID userId,
	@NotNull(message = "{validation.position.role}") String role, UUID roleId,
	@NotNull(message = "{validation.position.scope}") UUID scopeId,
	@NotNull(message = "{validation.position.dates}") LocalDate startOn,
	@NotNull(message = "{validation.position.dates}") LocalDate endOn) {
}
