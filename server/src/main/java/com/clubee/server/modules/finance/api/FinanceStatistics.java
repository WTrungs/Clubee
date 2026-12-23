package com.clubee.server.modules.finance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FinanceStatistics {

	ClubFinanceTotals clubTotals(UUID clubId, LocalDate from, LocalDate to);

	List<PersonalDues> duesOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to);

	Optional<EventFundTotals> eventFund(UUID eventId);

}
