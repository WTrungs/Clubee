package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.event.api.EventTaskScopeProvider;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.task.api.TaskAttention;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaskAttentionServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-28T03:00:00Z");

	private final UUID accountId = UUID.randomUUID();

	private final UUID colleagueId = UUID.randomUUID();

	private final UUID clubId = UUID.randomUUID();

	private final UUID otherClubId = UUID.randomUUID();

	@Mock
	private TaskRepository tasks;

	@Mock
	private MemberEventDuties duties;

	@Mock
	private EventTaskScopeProvider eventScopes;

	private TaskAttentionService service;

	@BeforeEach
	void setUp() {
		service = new TaskAttentionService(tasks, duties, eventScopes);
	}

	@Test
	void separatesWorkToStartFromWorkToReview() {
		Task review = task(clubId, null, colleagueId, accountId);
		review.start();
		review.submit("Đã xong", NOW);
		when(tasks.findAwaiting(accountId)).thenReturn(List.of(task(clubId, null, accountId, colleagueId),
			task(clubId, null, accountId, accountId), review));
		when(duties.describe(Set.of())).thenReturn(Map.of());

		assertThat(service.countFor(accountId, Set.of(clubId))).isEqualTo(Map.of(clubId, new TaskAttention(2, 1)));
		verifyNoInteractions(eventScopes);
	}

	@Test
	void lockedEventsAndEventsOfOtherClubsWithoutAPlaceAreLeftOut() {
		EventDutyScope running = scope(EventLifecycle.OPEN);
		EventDutyScope closed = scope(EventLifecycle.CLOSED);
		EventDutyScope cancelled = scope(EventLifecycle.CANCELLED);
		EventDutyScope notMine = scope(EventLifecycle.OPEN);
		when(tasks.findAwaiting(accountId)).thenReturn(List.of(
			task(otherClubId, running.eventId(), accountId, colleagueId),
			task(otherClubId, closed.eventId(), accountId, colleagueId),
			task(clubId, cancelled.eventId(), accountId, colleagueId),
			task(otherClubId, notMine.eventId(), accountId, colleagueId),
			task(otherClubId, null, accountId, colleagueId)));
		when(duties.describe(any())).thenReturn(Map.of(running.eventId(), running, closed.eventId(), closed,
			cancelled.eventId(), cancelled, notMine.eventId(), notMine));
		when(eventScopes.staffedEventIds(accountId)).thenReturn(Set.of(running.eventId(), closed.eventId()));

		assertThat(service.countFor(accountId, Set.of(clubId)))
			.isEqualTo(Map.of(otherClubId, new TaskAttention(1, 0)));
	}

	private EventDutyScope scope(EventLifecycle lifecycle) {
		UUID eventId = UUID.randomUUID();
		return new EventDutyScope(eventId, otherClubId, eventId, "Đêm nhạc", null, lifecycle, null);
	}

	private static Task task(UUID clubId, UUID eventId, UUID ownerId, UUID assignerId) {
		return Task.create(clubId, "CLB", eventId == null ? TaskScopeType.CLUB : TaskScopeType.EVENT, eventId,
			"Thuê loa", "", assignerId, ownerId, NOW, NOW.plusSeconds(3600), TaskPriority.MEDIUM);
	}

}
