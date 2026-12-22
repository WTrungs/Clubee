package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.club.api.ClubActivitySettings;
import com.clubee.server.modules.notification.api.SentNotices;
import com.clubee.server.modules.notification.api.SentNotices.Sent;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import com.clubee.server.modules.task.repository.TaskRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class TaskDeadlineSchedulerTest {

	private static final Instant NOW = Instant.parse("2026-11-10T03:00:00Z");

	private final UUID clubId = UUID.randomUUID();

	private final UUID assignerId = UUID.randomUUID();

	private final UUID ownerId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskService taskService;

	@Mock
	private TaskGuard guard;

	@Mock
	private TransactionTemplate transactionTemplate;

	private TaskDeadlineScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new TaskDeadlineScheduler(taskRepository, taskService, guard, new TaskNotices(sent),
			transactionTemplate, Clock.fixed(NOW, ClockConfig.ZONE));
		lenient().when(guard.activitySettingsOf(clubId)).thenReturn(ClubActivitySettings.DEFAULTS);
		lenient().when(guard.canAccessTaskClub(any(), any())).thenReturn(true);
		lenient().doAnswer(call -> {
			call.<Consumer<TransactionStatus>>getArgument(0).accept(null);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
	}

	@Test
	void remindsOnlyTheOwnerWithinTheClubWindow() {
		Task near = task(NOW.plus(Duration.ofHours(5)));
		Task far = task(NOW.plus(Duration.ofDays(10)));
		notReminded(near, far);
		when(taskRepository.markReminded(near.getId())).thenReturn(1);

		scheduler.sweep();

		assertThat(sent.only().title()).startsWith("Việc sắp đến hạn");
		assertThat(sent.only().recipients()).containsExactly(ownerId);
		verify(taskRepository, never()).markReminded(far.getId());
	}

	@Test
	void overdueTaskIsRecordedAndReportedToOwnerAndAssigner() {
		Task late = task(NOW.minusSeconds(60));
		overdue(late);
		when(taskRepository.markOverdueHandled(late.getId())).thenReturn(1);

		scheduler.sweep();

		assertThat(sent.only().title()).startsWith("Việc quá hạn");
		assertThat(sent.only().recipients()).containsExactly(ownerId, assignerId);
		verify(taskService).recordOverdueIfNeeded(late, NOW);
	}

	@Test
	void taskMarkedByAnotherRunIsNotReportedAgain() {
		Task near = task(NOW.plus(Duration.ofHours(5)));
		Task late = task(NOW.minusSeconds(60));
		notReminded(near);
		overdue(late);
		when(taskRepository.markReminded(near.getId())).thenReturn(0);
		when(taskRepository.markOverdueHandled(late.getId())).thenReturn(0);

		scheduler.sweep();

		assertThat(sent.all()).isEmpty();
		verify(taskService, never()).recordOverdueIfNeeded(any(), any());
	}

	@Test
	void taskFinishedWhileWaitingForTheLockIsLeftAlone() {
		Task near = task(NOW.plus(Duration.ofHours(5)));
		Task late = task(NOW.minusSeconds(60));
		notReminded(near);
		overdue(late);
		near.cancel("Không cần nữa");
		late.cancel("Không cần nữa");

		scheduler.sweep();

		assertThat(sent.all()).isEmpty();
		verify(taskRepository, never()).markReminded(any());
		verify(taskRepository, never()).markOverdueHandled(any());
	}

	@Test
	void taskOfALockedEventIsMarkedSilently() {
		Task near = task(NOW.plus(Duration.ofHours(5)));
		Task late = task(NOW.minusSeconds(60));
		notReminded(near);
		overdue(late);
		when(guard.lockReasonOf(any())).thenReturn("Sự kiện đã đóng");
		when(taskRepository.markReminded(near.getId())).thenReturn(1);
		when(taskRepository.markOverdueHandled(late.getId())).thenReturn(1);

		scheduler.sweep();

		assertThat(sent.all()).isEmpty();
		verify(taskService, never()).recordOverdueIfNeeded(any(), any());
	}

	@Test
	void peopleWhoCanNoLongerOpenTheTaskAreSkipped() {
		Task late = task(NOW.minusSeconds(60));
		overdue(late);
		when(taskRepository.markOverdueHandled(late.getId())).thenReturn(1);
		when(guard.canAccessTaskClub(late, ownerId)).thenReturn(false);

		scheduler.sweep();

		assertThat(sent.only().recipients()).containsExactly(assignerId);
	}

	@Test
	void oneFailingTaskDoesNotStopTheOthers() {
		Task broken = task(NOW.minusSeconds(120));
		Task late = task(NOW.minusSeconds(60));
		overdue(broken, late);
		doThrow(new IllegalStateException("down")).when(taskRepository).markOverdueHandled(broken.getId());
		when(taskRepository.markOverdueHandled(late.getId())).thenReturn(1);

		scheduler.sweep();

		assertThat(sent.all()).extracting(Sent::title).hasSize(1);
	}

	private void notReminded(Task... tasks) {
		when(taskRepository.findNotReminded(eq(NOW), any())).thenReturn(List.of(tasks));
		lockable(tasks);
	}

	private void overdue(Task... tasks) {
		when(taskRepository.findOverdueNotHandled(NOW)).thenReturn(List.of(tasks));
		lockable(tasks);
	}

	private void lockable(Task... tasks) {
		for (Task task : tasks) {
			lenient().when(taskRepository.findByIdAndClubIdForUpdate(task.getId(), clubId))
				.thenReturn(Optional.of(task));
		}
	}

	private Task task(Instant dueAt) {
		Task created = Task.create(clubId, "CLB Guitar", TaskScopeType.CLUB, null, "Thuê loa", "", assignerId,
			ownerId, NOW.minus(Duration.ofDays(3)), dueAt, TaskPriority.MEDIUM);
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
