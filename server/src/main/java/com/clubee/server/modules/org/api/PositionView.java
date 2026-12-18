package com.clubee.server.modules.org.api;

import java.time.LocalDate;
import java.util.UUID;

public record PositionView(UUID id, UUID clubId, UUID accountId, PositionRole role, LocalDate startOn,
	LocalDate endOn) {
}
