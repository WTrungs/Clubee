package com.clubee.server.modules.finance.repository;

import java.util.UUID;

public record DuesCampaignTotals(UUID campaignId, Long memberCount, Long settledCount, Long expectedAmount,
	Long collectedAmount) {

	public static DuesCampaignTotals empty(UUID campaignId) {
		return new DuesCampaignTotals(campaignId, 0L, 0L, 0L, 0L);
	}

}
