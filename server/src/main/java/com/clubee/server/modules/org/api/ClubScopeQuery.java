package com.clubee.server.modules.org.api;

import java.util.Optional;
import java.util.UUID;

public interface ClubScopeQuery {
	Optional<String> nameOf(UUID clubId);

	boolean isDissolved(UUID clubId);
}
