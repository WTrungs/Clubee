package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.FinanceCategory;
import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TransactionSummaryResponse(UUID id, UUID fundId, String fundName, TransactionType type, Flow flow,
	long amount, FinanceCategory category, String description, LocalDate occurredOn, TransactionStatus status,
	PersonRefResponse proposer, UUID originalId, Instant createdAt, boolean actionRequired) {
}
