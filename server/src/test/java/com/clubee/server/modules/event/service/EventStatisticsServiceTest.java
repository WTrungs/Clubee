package com.clubee.server.modules.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.event.api.EventStatusCount;
import com.clubee.server.modules.event.entity.Event;
import com.clubee.server.modules.event.entity.EventFormat;
import com.clubee.server.modules.event.entity.EventStatus;
import com.clubee.server.modules.event.repository.EventStatisticsRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventStatisticsServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	@Mock
	private EventStatisticsRepository repository;

	@Test
	void statusFollowsTheClockAndDraftsAreLeftOut() {
		EventStatisticsService service = new EventStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
		when(repository.findStartingIn(CLUB_ID, Instant.parse("2026-11-30T17:00:00Z"),
			Instant.parse("2026-12-31T17:00:00Z"))).thenReturn(List.of(
				event(EventStatus.CANCELLED, Duration.ofDays(3)), event(EventStatus.DRAFT, Duration.ofDays(3)),
				event(EventStatus.REGISTRATION_OPEN, Duration.ofDays(3)),
				event(EventStatus.REGISTRATION_OPEN, Duration.ofHours(-1)),
				event(EventStatus.REGISTRATION_OPEN, Duration.ofDays(-3)),
				event(EventStatus.APPROVED, Duration.ofDays(-4))));

		assertThat(service.statusCounts(CLUB_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
			.containsExactly(new EventStatusCount("REGISTRATION_OPEN", 1), new EventStatusCount("ONGOING", 1),
				new EventStatusCount("ENDED", 2), new EventStatusCount("CANCELLED", 1));
	}

	private static Event event(EventStatus status, Duration startsIn) {
		UUID leadId = UUID.randomUUID();
		Instant startAt = NOW.plus(startsIn);
		return Event.create(CLUB_ID, "CLB Guitar", "Workshop", "Nội dung", startAt, startAt.plus(Duration.ofHours(2)),
			EventFormat.OFFLINE, "Phòng A", null, 50, null, false, false, status, leadId, leadId, leadId);
	}

}
