package com.clubee.server.modules.term.api;

import java.util.Set;
import java.util.UUID;

public record OpenHandover(UUID id, Set<UUID> appointeeIds) {

	public OpenHandover {
		appointeeIds = Set.copyOf(appointeeIds);
	}

}
