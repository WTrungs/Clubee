package com.clubee.server.modules.task.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.SentNotices;
import com.clubee.server.modules.notification.api.SentNotices.Sent;
import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskPriority;
import com.clubee.server.modules.task.entity.TaskScopeType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class TaskNoticesTest {

	private static final Instant START = Instant.parse("2026-11-10T02:00:00Z");

	private static final Instant DUE = Instant.parse("2026-11-12T10:30:00Z");

	private final UUID clubId = UUID.randomUUID();

	private final UUID assignerId = UUID.randomUUID();

	private final UUID ownerId = UUID.randomUUID();

	private final UUID helperId = UUID.randomUUID();

	private final UUID newcomerId = UUID.randomUUID();

	private final SentNotices sent = new SentNotices();

	private final TaskNotices notices = new TaskNotices(sent);

	private final Task task = task();

	@Test
	void assignmentTellsOwnerAndCollaboratorsButNotTheAssigner() {
		notices.assigned(task, Set.of(helperId, assignerId), assignerId);

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactlyInAnyOrder(ownerId, helperId);
		assertThat(notice.title()).isEqualTo("Bạn được giao việc: Thuê loa");
		assertThat(notice.body()).isEqualTo("Hạn: 17:30 12/11/2026.");
		assertThat(notice.notice().category()).isEqualTo(NotificationCategory.TASK);
		assertThat(notice.notice().target()).isEqualTo(NotificationTarget.task(clubId, task.getId()));
	}

	@Test
	void ownerChangeTellsTheNewOwnerAndReleasesTheFormerOne() {
		UUID formerOwnerId = UUID.randomUUID();

		notices.updated(task, Set.of(helperId),
			new TaskBefore(formerOwnerId, Set.of(helperId), START, DUE, false), "Đổi người phụ trách", assignerId);

		assertThat(sent.all()).extracting(Sent::recipients).containsExactly(List.of(ownerId), List.of(formerOwnerId));
		assertThat(sent.all()).extracting(Sent::title).containsExactly(
			"Bạn được giao việc: Thuê loa", "Bạn không còn là người chính của việc: Thuê loa");
		assertThat(sent.all()).extracting(Sent::body).containsExactly(
			"Hạn: 17:30 12/11/2026. Lý do: Đổi người phụ trách", "Lý do: Đổi người phụ trách");
		assertThat(sent.all().getLast().notice().target()).isNull();
	}

	@Test
	void formerOwnerWhoStaysAsCollaboratorIsOnlyToldAboutHelping() {
		UUID formerOwnerId = UUID.randomUUID();

		notices.updated(task, Set.of(formerOwnerId),
			new TaskBefore(formerOwnerId, Set.of(), START, DUE, false), "Đổi vai trò", assignerId);

		assertThat(sent.titlesFor(formerOwnerId)).containsExactly("Bạn được thêm phối hợp việc: Thuê loa");
	}

	@Test
	void collaboratorWhoBecomesOwnerIsNotToldTheyLeft() {
		notices.updated(task, Set.of(),
			new TaskBefore(helperId, Set.of(ownerId, newcomerId), START, DUE, false), "Đổi vai trò", assignerId);

		assertThat(sent.titlesFor(ownerId)).containsExactly("Bạn được giao việc: Thuê loa");
		assertThat(sent.titlesFor(newcomerId)).containsExactly("Bạn không còn phối hợp việc: Thuê loa");
	}

	@Test
	void dueChangeReachesOnlyPeopleWhoWereAlreadyOnTheTask() {
		notices.updated(task, Set.of(helperId, newcomerId),
			new TaskBefore(ownerId, Set.of(helperId), START.minusSeconds(3600), DUE.minusSeconds(3600), false),
			"Dời theo lịch phòng", assignerId);

		Sent change = sent.all().getLast();
		assertThat(change.recipients()).containsExactlyInAnyOrder(ownerId, helperId);
		assertThat(change.title()).isEqualTo("Hạn việc Thuê loa đổi thành 17:30 12/11/2026");
		assertThat(change.body()).isEqualTo("Bắt đầu: 09:00 10/11/2026. Lý do: Dời theo lịch phòng");
		assertThat(sent.titlesFor(newcomerId)).containsExactly("Bạn được thêm phối hợp việc: Thuê loa");
	}

	@Test
	void startAndPrerequisiteChangesHaveTheirOwnMessages() {
		notices.updated(task, Set.of(),
			new TaskBefore(ownerId, Set.of(), START.minusSeconds(3600), DUE, true), "Chờ việc trước", assignerId);

		assertThat(sent.titlesFor(ownerId)).containsExactly(
			"Thời điểm bắt đầu việc Thuê loa đổi thành 09:00 10/11/2026",
			"Việc tiền đề của Thuê loa đã thay đổi");
	}

	@Test
	void returnedAndCancelledTasksCarryTheReason() {
		task.requestChanges("Thiếu báo giá");
		notices.changesRequested(task, assignerId);
		task.cancel("Đã có loa sẵn");
		notices.cancelled(task, Set.of(helperId), assignerId);

		assertThat(sent.all()).extracting(Sent::title)
			.containsExactly("Việc bị trả lại: Thuê loa", "Việc đã bị hủy: Thuê loa");
		assertThat(sent.all()).extracting(Sent::body)
			.containsExactly("Nhận xét: Thiếu báo giá", "Lý do: Đã có loa sẵn");
		assertThat(sent.all().getFirst().recipients()).containsExactly(ownerId);
		assertThat(sent.all().getLast().recipients()).containsExactlyInAnyOrder(ownerId, helperId);
	}

	@Test
	void commentReachesAssignerOwnerAndCollaboratorsExceptTheAuthor() {
		notices.commented(task, Set.of(helperId), "Minh", "a".repeat(141), ownerId);

		Sent notice = sent.only();
		assertThat(notice.recipients()).containsExactlyInAnyOrder(assignerId, helperId);
		assertThat(notice.title()).isEqualTo("Minh bình luận: Thuê loa");
		assertThat(notice.body()).isEqualTo("a".repeat(140) + "…");
	}

	@Test
	void excerptNeverSplitsAnEmoji() {
		assertThat(TaskNotices.excerpt("a".repeat(140))).isEqualTo("a".repeat(140));
		assertThat(TaskNotices.excerpt("a".repeat(139) + "🎸 xong")).isEqualTo("a".repeat(139) + "…");
	}

	@Test
	void deadlineNoticesComeFromTheSystem() {
		notices.dueSoon(task, List.of(ownerId));
		notices.overdue(task, List.of(ownerId, assignerId));

		assertThat(sent.all()).extracting(Sent::title)
			.containsExactly("Việc sắp đến hạn: Thuê loa", "Việc quá hạn: Thuê loa");
		assertThat(sent.all()).extracting(Sent::body).containsOnly("Hạn: 17:30 12/11/2026.");
		assertThat(sent.all()).allSatisfy(notice -> assertThat(notice.notice().actorId()).isNull());
	}

	private Task task() {
		Task created = Task.create(clubId, "CLB Guitar", TaskScopeType.CLUB, null, "Thuê loa", "", assignerId,
			ownerId, START, DUE, TaskPriority.MEDIUM);
		ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
		return created;
	}

}
