package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdvanceDetailResponse(UUID id, UUID fundId, String fundName, PersonRefResponse requester, long amount,
	String purpose, FinanceCategory category, LocalDate settleBy, AdvanceStatus status, boolean overdue,
	Instant createdAt, boolean actionRequired, PersonRefResponse approver, Instant decidedAt, String rejectionReason,
	PersonRefResponse disbursedBy, LocalDate disbursedOn, UUID disbursementTxId, List<AdvanceLineResponse> lines,
	long confirmedAmount, AdvanceClosureResponse closure, List<String> allowedActions, long version) {
}
