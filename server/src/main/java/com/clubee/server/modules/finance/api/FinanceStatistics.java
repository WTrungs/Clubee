package com.clubee.server.modules.finance.api;

import java.time.LocalDate;
import java.util.UUID;

public interface FinanceStatistics {

	ClubFinanceTotals clubTotals(UUID clubId, LocalDate from, LocalDate to);

}
