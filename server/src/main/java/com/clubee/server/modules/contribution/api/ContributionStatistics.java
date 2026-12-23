package com.clubee.server.modules.contribution.api;

import java.time.LocalDate;
import java.util.UUID;

public interface ContributionStatistics {

	ContributionTotals totalsOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to);

}
