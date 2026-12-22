package com.clubee.server.modules.event.dto;

public record CoHostDecisionRequest(String decision, String note, Long version) {
	public CoHostDecisionRequest {
		note = note == null ? null : note.trim();
	}
}
