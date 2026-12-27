package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.entity.Term;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TermListItemResponse(UUID id, String name, LocalDate startOn, LocalDate endOn,
		TermStatus status, long version, List<String> allowedActions) {

	public static TermListItemResponse from(Term term) {
		return new TermListItemResponse(term.getId(), term.getName(), term.getStartOn(), term.getEndOn(),
			term.getStatus(), term.getVersion(), List.of());
	}

}
