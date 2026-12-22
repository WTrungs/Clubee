package com.clubee.server.modules.asset.dto;

public record LoanDecisionRequest(Long version, String reason) {

	public LoanDecisionRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
