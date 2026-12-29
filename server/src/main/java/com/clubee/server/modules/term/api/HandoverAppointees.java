package com.clubee.server.modules.term.api;

import java.util.Optional;
import java.util.UUID;

public interface HandoverAppointees {

	Optional<OpenHandover> findOpen(UUID clubId);

	default boolean includes(UUID clubId, UUID accountId) {
		return findOpen(clubId).filter(handover -> handover.appointeeIds().contains(accountId)).isPresent();
	}

}
