package com.clubee.server.modules.event.dto;

public record CoHostDecisionRequest(
		String decision,
		String note,
		Long version) {

	public CoHostDecisionRequest {
		decision = decision == null ? "" : decision.strip();
		note = note == null ? "" : note.strip();
	}

}
