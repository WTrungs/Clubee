package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.AdvanceClosureKind;
import java.time.Instant;
import java.util.UUID;

public record AdvanceClosureResponse(AdvanceClosureKind kind, long amount, UUID transactionId,
	PersonRefResponse closedBy, Instant closedAt) {
}
