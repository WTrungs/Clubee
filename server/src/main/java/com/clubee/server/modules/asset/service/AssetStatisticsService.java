package com.clubee.server.modules.asset.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.asset.api.AssetStatistics;
import com.clubee.server.modules.asset.api.AssetTotals;
import com.clubee.server.modules.asset.repository.AssetLoanTotals;
import com.clubee.server.modules.asset.repository.AssetQuantityTotals;
import com.clubee.server.modules.asset.repository.AssetStatisticsRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AssetStatisticsService implements AssetStatistics {

	private final AssetStatisticsRepository repository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public AssetTotals totalsOf(UUID clubId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		AssetQuantityTotals quantities = repository.quantitiesOf(clubId);
		AssetLoanTotals loans = repository.loansOf(clubId, LocalDate.now(clock), range.start(), range.end());
		return new AssetTotals(quantities.assetCount(), quantities.good(), quantities.damaged(), quantities.lost(),
			quantities.disposed(), quantities.heldValue(), loans.onLoan(), loans.overdue(), loans.decidedInRange(),
			repository.countIncidents(clubId, range.start(), range.end()));
	}

}
