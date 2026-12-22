package com.clubee.server.modules.finance.dto;

import java.time.LocalDate;
import java.util.UUID;

public record UnpaidDuesRowResponse(UUID itemId, UUID campaignId, String campaignName, PersonRefResponse member,
	long owed, LocalDate dueOn, boolean overdue) {
}
