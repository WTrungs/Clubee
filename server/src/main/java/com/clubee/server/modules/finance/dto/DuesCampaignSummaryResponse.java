package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.DuesCampaignStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DuesCampaignSummaryResponse(UUID id, String name, long amount, LocalDate dueOn,
	DuesCampaignStatus status, long memberCount, long settledCount, long expectedAmount, long collectedAmount,
	Instant openedAt, Instant closedAt) {
}
