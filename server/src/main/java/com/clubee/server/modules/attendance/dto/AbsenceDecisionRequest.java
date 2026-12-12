package com.clubee.server.modules.attendance.dto;

public record AbsenceDecisionRequest(String decision, String note, Long version) {

	public AbsenceDecisionRequest {
		decision = decision == null ? "" : decision.strip();
		note = note == null ? "" : note.strip();
	}

}
