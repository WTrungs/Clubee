package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TransactionDetailResponse(UUID id, UUID fundId, String fundName, TransactionType type, Flow flow,
	long amount, FinanceCategory category, String description, LocalDate occurredOn, TransactionStatus status,
	PersonRefResponse proposer, UUID originalId, Instant createdAt, boolean actionRequired, UUID advanceId,
	PersonRefResponse approver, PersonRefResponse poster, List<FileRefResponse> attachments,
	List<FileRefResponse> receipts, Long approvedAmount, Long actualAmount, String postNote,
	TransactionRefResponse supplementOf, List<TransactionRefResponse> supplements, TransactionRefResponse original,
	List<TransactionRefResponse> adjustments, String counterpartFundName, String rejectionReason, Instant decidedAt,
	Instant postedAt, PersonRefResponse cancelledBy, Instant cancelledAt, String cancellationReason,
	List<String> allowedActions, long version) {
}
