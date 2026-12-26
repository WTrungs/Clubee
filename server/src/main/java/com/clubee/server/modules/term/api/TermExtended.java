package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TermExtended(UUID clubId, UUID termId, String termName, UUID actorId,
		LocalDate fromEndOn, LocalDate toEndOn, String reason, List<TermExtensionContext.MovedPosition> positions) {

	public TermExtended {
		positions = List.copyOf(positions);
	}
}
