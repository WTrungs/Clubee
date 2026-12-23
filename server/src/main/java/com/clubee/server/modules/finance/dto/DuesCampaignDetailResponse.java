package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.DuesCampaignStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DuesCampaignDetailResponse(UUID id, String name, long amount, LocalDate dueOn,
	DuesCampaignStatus status, long memberCount, long settledCount, long expectedAmount, long collectedAmount,
	Instant openedAt, Instant closedAt, PersonRefResponse openedBy, PersonRefResponse closedBy, boolean hasPayments,
	List<String> allowedActions, long version) {
}
