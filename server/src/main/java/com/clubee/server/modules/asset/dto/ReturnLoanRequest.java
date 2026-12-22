package com.clubee.server.modules.asset.dto;

public record ReturnLoanRequest(
		Integer good,
		Integer damaged,
		Integer lost,
		String note,
		ReturnIncidentInput incident,
		Long version) {

	public ReturnLoanRequest {
		note = note == null ? "" : note.strip();
	}

}
