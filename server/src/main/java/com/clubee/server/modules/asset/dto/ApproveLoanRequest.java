package com.clubee.server.modules.asset.dto;

public record ApproveLoanRequest(Long version, Boolean acknowledgeConflicts) {

	public ApproveLoanRequest {
		acknowledgeConflicts = Boolean.TRUE.equals(acknowledgeConflicts);
	}

}
