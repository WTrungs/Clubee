package com.clubee.server.modules.asset.api;

import java.time.LocalDate;
import java.util.UUID;

public interface AssetStatistics {

	AssetTotals totalsOf(UUID clubId, LocalDate from, LocalDate to);

}
