package com.clubee.server.modules.contribution.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.contribution.api.ContributionTotals;
import com.clubee.server.modules.contribution.api.SourcePoints;
import com.clubee.server.modules.contribution.entity.ContributionSource;
import com.clubee.server.modules.contribution.repository.ContributionRecordRepository;
import com.clubee.server.modules.contribution.repository.SourceTotalRow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ContributionStatisticsServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID ACCOUNT_ID = UUID.randomUUID();

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	private static final Instant START = Instant.parse("2026-11-30T17:00:00Z");

	private static final Instant END = Instant.parse("2026-12-31T17:00:00Z");

	@Mock
	private ContributionRecordRepository recordRepository;

	@InjectMocks
	private ContributionStatisticsService service;

	@Test
	void sourcesFollowTheEnumOrderAndAddUp() {
		when(recordRepository.totalsOf(CLUB_ID, ACCOUNT_ID, START, END)).thenReturn(List.of(
			new SourceTotalRow(ACCOUNT_ID, ContributionSource.MANUAL, -2, 1),
			new SourceTotalRow(ACCOUNT_ID, ContributionSource.ATTENDANCE, 15, 3)));

		assertThat(service.totalsOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).isEqualTo(new ContributionTotals(13, List.of(
			new SourcePoints("ATTENDANCE", "Điểm danh", 15, 3),
			new SourcePoints("MANUAL", "Điều chỉnh thủ công", -2, 1))));
	}

	@Test
	void noRecordMeansZero() {
		when(recordRepository.totalsOf(CLUB_ID, ACCOUNT_ID, START, END)).thenReturn(List.of());

		assertThat(service.totalsOf(CLUB_ID, ACCOUNT_ID, FROM, TO)).isEqualTo(new ContributionTotals(0, List.of()));
	}

}
