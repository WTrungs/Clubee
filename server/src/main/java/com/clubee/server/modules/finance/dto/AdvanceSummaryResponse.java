package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.entity.FinanceCategory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record AdvanceSummaryResponse(UUID id, UUID fundId, String fundName, PersonRefResponse requester, long amount,
	String purpose, FinanceCategory category, LocalDate settleBy, AdvanceStatus status, boolean overdue,
	Instant createdAt, boolean actionRequired) {
}
