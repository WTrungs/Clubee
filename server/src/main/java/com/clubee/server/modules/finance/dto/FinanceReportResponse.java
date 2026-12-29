package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.FinanceCategory;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record FinanceReportResponse(LocalDate from, LocalDate to, String label, FinanceCategory category,
	EventRef event, long totalIncome, long totalExpense, long net, List<CategoryRow> byCategory,
	List<FundRow> byFund, List<MonthRow> byMonth, long overdueAdvanceCount, long unpaidDuesCount,
	List<FlaggedRow> flagged) {

	public record EventRef(UUID id, String name) {
	}

	public record CategoryRow(FinanceCategory category, long income, long expense) {
	}

	public record FundRow(UUID fundId, String fundName, UUID eventId, long income, long expense) {
	}

	public record MonthRow(String month, long income, long expense) {
	}

	public record FlaggedRow(UUID transactionId, String description, long amount, LocalDate occurredOn,
		String fundName, PersonRefResponse person) {
	}

}
