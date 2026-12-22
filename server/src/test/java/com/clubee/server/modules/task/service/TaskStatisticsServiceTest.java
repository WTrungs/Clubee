package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.OpenTaskTotals;
import com.clubee.server.modules.task.repository.TaskCompletion;
import com.clubee.server.modules.task.repository.TaskStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaskStatisticsServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID OWNER_ID = UUID.randomUUID();

	private static final Instant NOW = Instant.parse("2026-12-18T03:00:00Z");

	@Mock
	private TaskStatisticsRepository repository;

	@Test
	void completionsSplitAtTheDueMoment() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
		Instant due = Instant.parse("2026-12-10T10:00:00Z");
		when(repository.findCompletions(CLUB_ID, OWNER_ID, Instant.parse("2026-11-30T17:00:00Z"),
			Instant.parse("2026-12-31T17:00:00Z"))).thenReturn(List.of(
				new TaskCompletion(UUID.randomUUID(), due, due.minusSeconds(60)),
				new TaskCompletion(UUID.randomUUID(), due, due),
				new TaskCompletion(UUID.randomUUID(), due, due.plusSeconds(1))));
		when(repository.countOpen(CLUB_ID, OWNER_ID, TaskStatus.OPEN, NOW)).thenReturn(new OpenTaskTotals(4, 1));

		assertThat(service.tallyOf(CLUB_ID, OWNER_ID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
			.isEqualTo(new TaskTally(2, 1, 4, 1));
	}

}
