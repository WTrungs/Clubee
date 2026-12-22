package com.clubee.server.modules.asset.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AssetLoanResponse(
		UUID id,
		AssetRefResponse asset,
		AssetPersonRef borrower,
		String borrowerDepartment,
		LoanProgramResponse program,
		int quantity,
		String purpose,
		LocalDate borrowOn,
		LocalDate dueOn,
		String status,
		boolean overdue,
		boolean awaitingPickup,
		Instant requestedAt,
		AssetPersonRef decidedBy,
		Instant decidedAt,
		String rejectReason,
		Instant returnedAt,
		AssetPersonRef returnedBy,
		ReturnedCountsDto returned,
		String returnNote,
		Instant withdrawnAt,
		LoanPriorityResponse priority,
		List<LoanBlockerResponse> approveConflicts,
		long incidentCount,
		boolean actionRequired,
		List<String> allowedActions,
		long version) {
}
