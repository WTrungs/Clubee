package com.clubee.server.modules.term.api;

import java.time.LocalDate;
import java.util.UUID;

public interface TermProvisioning {

	UUID configureRunningTerm(UUID clubId, String name, LocalDate startOn, LocalDate endOn);

	UUID createClosedTermIfMissing(UUID clubId, String name, LocalDate startOn, LocalDate endOn, UUID createdBy);

}
