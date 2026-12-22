package com.clubee.server.modules.finance.api;

public record EventFundTotals(long balance, long income, long expense, long pendingCount, long pendingAmount,
	long openAdvanceCount) {
}
