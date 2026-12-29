package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.FundStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FundDetailResponse(UUID id, FundKind kind, String name, FundEventRefResponse event, FundStatus status,
	long balance, int actionCount, long receiptThreshold, boolean refundOnly, Long pendingCount, Instant settledAt,
	PersonRefResponse settledBy, List<CoHostClubRefResponse> coHosts, int advanceSettleDays, Long openAdvanceCount,
	List<String> allowedActions, long version, ActionCounts actionCounts) {

	public record ActionCounts(int requests, int advances) {
	}

}
