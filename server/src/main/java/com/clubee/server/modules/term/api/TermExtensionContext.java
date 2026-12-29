package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface TermExtensionContext {

	boolean canExtend(UUID clubId, UUID accountId);

	int count(TermView term);

	List<MovedPosition> extend(TermView term, LocalDate endOn);

	record MovedPosition(UUID id, UUID accountId, String title) {
	}
}
