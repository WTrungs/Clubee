package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TermApi {

	TermView startFirstTerm(UUID clubId, LocalDate startOn, UUID createdBy);

	Optional<TermView> findCurrent(UUID clubId);

	boolean hasPreparing(UUID clubId);

	List<TermView> listByClub(UUID clubId);

	Optional<TermView> findById(UUID clubId, UUID termId);

}
