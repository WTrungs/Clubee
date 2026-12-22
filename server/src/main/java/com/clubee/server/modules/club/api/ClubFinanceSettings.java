package com.clubee.server.modules.club.api;

public record ClubFinanceSettings(long expenseReceiptThreshold, int advanceSettleDays, String semester1Start,
	String semester2Start, String summerStart) {
}
