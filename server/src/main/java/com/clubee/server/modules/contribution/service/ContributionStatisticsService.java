package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.time.DayRange;
import com.clubee.server.modules.contribution.api.ContributionStatistics;
import com.clubee.server.modules.contribution.api.ContributionTotals;
import com.clubee.server.modules.contribution.api.SourcePoints;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.SourceTotalRow;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ContributionStatisticsService implements ContributionStatistics {

	private final ContributionRecordRepository recordRepository;

	@Override
	@Transactional(readOnly = true)
	public ContributionTotals totalsOf(UUID clubId, UUID accountId, LocalDate from, LocalDate to) {
		DayRange range = DayRange.of(from, to);
		List<SourcePoints> bySource = recordRepository.totalsOf(clubId, accountId, range.start(), range.end()).stream()
			.sorted(Comparator.comparing(SourceTotalRow::source))
			.map(row -> new SourcePoints(row.source().name(),
				ContributionExportService.SOURCE_LABELS.get(row.source()), row.points(), row.count()))
			.toList();
		return new ContributionTotals(bySource.stream().mapToLong(SourcePoints::points).sum(), bySource);
	}

}
