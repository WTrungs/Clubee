package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.DuesCampaignStatus;
import com.clubee.server.modules.finance.entity.DuesExemptionKind;
import com.clubee.server.modules.finance.entity.DuesItemStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MyDuesItemResponse(UUID id, Campaign campaign, long amountDue, long paidAmount, long remaining,
	DuesItemStatus status, boolean overdue, Exemption exemption, List<DuesPaymentResponse> payments) {

	public record Campaign(UUID id, UUID clubId, String clubName, String name, long amount, LocalDate dueOn,
		DuesCampaignStatus status) {
	}

	public record Exemption(DuesExemptionKind kind, String reason) {
	}

}
