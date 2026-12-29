package com.clubee.server.modules.org.dto;

import com.clubee.server.modules.account.api.PersonName;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PersonnelChangeListResponse(List<PersonnelChangeResponse> content, int page, int size,
		long totalElements, int totalPages, Term term, List<PersonName> people) {
	public record Term(UUID id, String name, LocalDate startOn, LocalDate endOn, boolean closed) {
	}
}
