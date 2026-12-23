package com.clubee.server.modules.finance.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface FinanceProvisioning {

	UUID ensureGeneralFund(UUID clubId);

	UUID ensureEventFund(UUID clubId, UUID eventId, UUID settledBy, Instant settledAt);

	UUID addIncomeIfMissing(UUID fundId, long amount, String category, String description, LocalDate occurredOn,
		UUID actorId, Instant at);

	UUID addExpenseIfMissing(UUID fundId, long amount, Long actualAmount, String category, String description,
		String status, UUID proposerId, UUID approverId, UUID posterId, LocalDate occurredOn, Instant at,
		String noteOrReason, boolean createSupplementIfOver);

	UUID addTransferIfMissing(UUID sourceFundId, UUID targetFundId, long amount, String description, LocalDate occurredOn,
		UUID actorId, Instant at);

	UUID createDuesCampaignIfMissing(UUID clubId, String name, long amount, LocalDate dueOn, UUID openedBy,
		Instant openedAt, UUID closedBy, Instant closedAt);

	void addDuesItemIfMissing(SeedDuesItem spec);

	void addAdvanceIfMissing(SeedAdvance spec);

	record SeedDuesItem(
		UUID campaignId,
		UUID clubId,
		UUID membershipId,
		UUID accountId,
		String memberName,
		String departmentName,
		String exemptionKind,
		Long reducedAmount,
		String exemptionReason,
		UUID exemptionBy,
		Instant exemptionAt,
		long paidAmount,
		LocalDate paidOn,
		UUID confirmedBy,
		Instant confirmedAt,
		UUID generalFundId) {
	}

	record SeedAdvanceLine(
		long amount,
		String description,
		LocalDate spentOn,
		String status,
		Instant submittedAt,
		UUID decidedBy,
		Instant decidedAt,
		String returnNote) {
	}

	record SeedAdvance(
		UUID fundId,
		UUID requesterId,
		long amount,
		String purpose,
		String category,
		LocalDate settleBy,
		String status,
		UUID approverId,
		Instant decidedAt,
		String rejectionReason,
		UUID disbursedBy,
		LocalDate disbursedOn,
		List<SeedAdvanceLine> lines,
		String closureKind,
		UUID closedBy,
		Instant closedAt) {
	}

}
