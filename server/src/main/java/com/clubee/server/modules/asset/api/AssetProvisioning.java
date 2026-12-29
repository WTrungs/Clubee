package com.clubee.server.modules.asset.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface AssetProvisioning {

	UUID createAssetIfMissing(SeedAsset spec);

	UUID addLoanIfMissing(SeedLoan spec);

	void addIncidentIfMissing(SeedIncident spec);

	record SeedAsset(
		UUID clubId,
		String name,
		String category,
		Long unitValue,
		String location,
		UUID custodianId,
		String note,
		int goodQty,
		int damagedQty,
		int lostQty,
		int disposedQty,
		UUID createdBy,
		String createdByName,
		Instant createdAt) {
	}

	record SeedLoan(
		UUID clubId,
		UUID assetId,
		String assetName,
		UUID borrowerId,
		String borrowerName,
		int quantity,
		String purpose,
		LocalDate borrowOn,
		LocalDate dueOn,
		String status,
		Instant requestedAt,
		UUID decidedBy,
		Instant decidedAt,
		String rejectReason,
		UUID returnedBy,
		Instant returnedAt,
		Integer returnedGood,
		Integer returnedDamaged,
		Integer returnedLost,
		String returnNote,
		String programType,
		UUID programId,
		String programName,
		Instant withdrawnAt) {
	}

	record SeedIncident(
		UUID clubId,
		UUID assetId,
		String assetName,
		UUID loanId,
		UUID borrowerId,
		String borrowerName,
		String kind,
		int quantity,
		String description,
		String resolution,
		String resolutionNote,
		UUID reportedBy,
		String reportedByName,
		Instant reportedAt) {
	}

}
