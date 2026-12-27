package com.clubee.server.modules.term.dto;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.term.entity.TermExtension;
import java.time.Instant;
import java.time.LocalDate;

public record TermExtensionResponse(LocalDate fromEndOn, LocalDate toEndOn, String reason,
		PersonName extendedBy, Instant extendedAt, int movedPositions) {

	public static TermExtensionResponse from(TermExtension extension) {
		return new TermExtensionResponse(extension.getFromEndOn(), extension.getToEndOn(), extension.getReason(),
			new PersonName(extension.getExtendedBy(), extension.getActorName()), extension.getExtendedAt(), extension.getMovedPositions());
	}
}
