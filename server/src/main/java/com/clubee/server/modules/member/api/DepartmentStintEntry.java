package com.clubee.server.modules.member.api;

import com.clubee.server.modules.account.api.PersonName;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DepartmentStintEntry(UUID id, UUID membershipId, PersonName person, MainDepartment department,
	LocalDate fromOn, LocalDate toOn, PersonName changedBy, Instant openedAt) {

	public boolean cancelledSameDay() {
		return toOn != null && toOn.isBefore(fromOn);
	}

}
