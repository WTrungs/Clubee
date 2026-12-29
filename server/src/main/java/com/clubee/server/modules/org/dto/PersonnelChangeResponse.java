package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PersonnelChangeResponse(UUID id, Instant at, LocalDate effectiveOn, String kind, PersonName person,
		String before, String after, PersonName actor, String reason) {
}
