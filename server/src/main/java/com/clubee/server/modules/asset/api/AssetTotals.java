package com.clubee.server.modules.asset.api;

public record AssetTotals(long assetCount, long good, long damaged, long lost, long disposed, long heldValue,
	long onLoan, long overdueLoans, long loansInRange, long incidentsInRange) {
}
