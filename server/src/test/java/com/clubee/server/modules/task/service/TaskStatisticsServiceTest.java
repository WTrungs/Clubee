package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.task.api.SubcommitteeTasks;
import com.clubee.server.modules.task.api.TaskProgress;
import com.clubee.server.modules.task.api.TaskTally;
import com.clubee.server.modules.task.entity.TaskStatus;
import com.clubee.server.modules.task.repository.OpenTaskTotals;
import com.clubee.server.modules.task.repository.SubcommitteeTaskCount;
import com.clubee.server.modules.task.repository.TaskCompletion;
import com.clubee.server.modules.task.repository.TaskStatisticsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

	private static final Instant MONTH_START = Instant.parse("2026-11-30T17:00:00Z");

	private static final Instant MONTH_END = Instant.parse("2026-12-31T17:00:00Z");

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private static final LocalDate TO = LocalDate.of(2026, 12, 31);

	@Mock
	private TaskStatisticsRepository repository;

	@Test
	void completionsSplitAtTheDueMoment() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
		Instant due = Instant.parse("2026-12-10T10:00:00Z");
		when(repository.findCompletions(CLUB_ID, List.of(OWNER_ID), MONTH_START, MONTH_END)).thenReturn(List.of(
			new TaskCompletion(UUID.randomUUID(), OWNER_ID, due, due.minusSeconds(60)),
			new TaskCompletion(UUID.randomUUID(), OWNER_ID, due, due),
			new TaskCompletion(UUID.randomUUID(), OWNER_ID, due, due.plusSeconds(1))));
		when(repository.countOpen(CLUB_ID, List.of(OWNER_ID), TaskStatus.OPEN, NOW))
			.thenReturn(List.of(new OpenTaskTotals(OWNER_ID, 4, 1)));

		assertThat(service.tallyOf(CLUB_ID, OWNER_ID, FROM, TO)).isEqualTo(new TaskTally(2, 1, 4, 1));
	}

	@Test
	void talliesCoverEveryRequestedPersonWithOneQueryEach() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
		Instant due = Instant.parse("2026-12-10T10:00:00Z");
		UUID busy = UUID.randomUUID();
		UUID idle = UUID.randomUUID();
		List<UUID> people = List.of(OWNER_ID, busy, idle);
		when(repository.findCompletions(CLUB_ID, people, MONTH_START, MONTH_END)).thenReturn(List.of(
			new TaskCompletion(UUID.randomUUID(), OWNER_ID, due, due),
			new TaskCompletion(UUID.randomUUID(), OWNER_ID, due, due.plusSeconds(1))));
		when(repository.countOpen(CLUB_ID, people, TaskStatus.OPEN, NOW))
			.thenReturn(List.of(new OpenTaskTotals(busy, 3, 2)));

		assertThat(service.talliesOf(CLUB_ID, people, FROM, TO)).isEqualTo(Map.of(OWNER_ID, new TaskTally(1, 1, 0, 0),
			busy, new TaskTally(0, 0, 3, 2), idle, new TaskTally(0, 0, 0, 0)));
	}

	@Test
	void nobodyNeedsNoTallyQuery() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));

		assertThat(service.talliesOf(CLUB_ID, List.of(), FROM, TO)).isEmpty();
		verifyNoInteractions(repository);
	}

	@Test
	void subcommitteeTasksAddUpByTeamAndByOwner() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));
		UUID logistics = UUID.randomUUID();
		UUID media = UUID.randomUUID();
		UUID otherOwner = UUID.randomUUID();
		List<UUID> teams = List.of(logistics, media);
		when(repository.countBySubcommittee(CLUB_ID, teams, NOW)).thenReturn(List.of(
			new SubcommitteeTaskCount(logistics, OWNER_ID, TaskStatus.ASSIGNED, 3, 1),
			new SubcommitteeTaskCount(logistics, OWNER_ID, TaskStatus.DONE, 2, 2),
			new SubcommitteeTaskCount(logistics, otherOwner, TaskStatus.IN_PROGRESS, 1, 0),
			new SubcommitteeTaskCount(media, OWNER_ID, TaskStatus.PENDING_REVIEW, 1, 1)));

		SubcommitteeTasks tasks = service.subcommitteeTasks(CLUB_ID, teams);

		assertThat(tasks.bySubcommittee()).isEqualTo(Map.of(logistics, new TaskProgress(6, 3, 1, 0, 2, 1), media,
			new TaskProgress(1, 0, 0, 1, 0, 1)));
		assertThat(tasks.byOwner()).isEqualTo(Map.of(OWNER_ID, new TaskProgress(6, 3, 0, 1, 2, 2), otherOwner,
			new TaskProgress(1, 0, 1, 0, 0, 0)));
		assertThat(tasks.byOwner().get(OWNER_ID).open()).isEqualTo(4);
	}

	@Test
	void eventWithoutSubcommitteesNeedsNoTaskQuery() {
		TaskStatisticsService service = new TaskStatisticsService(repository, Clock.fixed(NOW, ClockConfig.ZONE));

		assertThat(service.subcommitteeTasks(CLUB_ID, List.of())).isEqualTo(new SubcommitteeTasks(Map.of(), Map.of()));
		verifyNoInteractions(repository);
	}

}
