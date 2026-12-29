package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.FundKind;
import com.clubee.server.modules.finance.entity.FundStatus;
import java.util.UUID;

public record FundSummaryResponse(UUID id, FundKind kind, String name, FundEventRefResponse event, FundStatus status,
	long balance, int actionCount) {
}
