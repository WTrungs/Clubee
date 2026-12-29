package com.clubee.server.modules.task.service;

import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.notification.api.Notice;
import com.clubee.server.modules.notification.api.NotificationCategory;
import com.clubee.server.modules.notification.api.NotificationTarget;
import com.clubee.server.modules.notification.api.Notifier;
import com.clubee.server.modules.task.entity.Task;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class TaskNotices {

	private static final int EXCERPT_MAX = 140;

	private final Notifier notifier;

	void assigned(Task task, Collection<UUID> collaboratorIds, UUID actorId) {
		send(participants(task, collaboratorIds), task, "Bạn được giao việc: " + task.getTitle(), dueLine(task),
			actorId);
	}

	void updated(Task task, Set<UUID> collaboratorIds, TaskBefore before, String reason, UUID actorId) {
		String why = "Lý do: " + reason;
		boolean ownerChanged = !task.getOwnerId().equals(before.ownerId());
		Set<UUID> newcomers = without(collaboratorIds, before.collaboratorIds());
		if (ownerChanged) {
			send(List.of(task.getOwnerId()), task, "Bạn được giao việc: " + task.getTitle(),
				dueLine(task) + " " + why, actorId);
			if (!collaboratorIds.contains(before.ownerId())) {
				sendWithoutTarget(List.of(before.ownerId()), task,
					"Bạn không còn là người chính của việc: " + task.getTitle(), why, actorId);
			}
		}
		send(newcomers, task, "Bạn được thêm phối hợp việc: " + task.getTitle(), dueLine(task) + " " + why, actorId);
		Set<UUID> removed = without(before.collaboratorIds(), collaboratorIds);
		removed.remove(task.getOwnerId());
		sendWithoutTarget(removed, task, "Bạn không còn phối hợp việc: " + task.getTitle(), why, actorId);

		if (ownerChanged) {
			newcomers.add(task.getOwnerId());
		}
		scheduleChanged(without(participants(task, collaboratorIds), newcomers), task, before, why, actorId);
	}

	void handedOver(Task task, UUID recipientId, String title, UUID actorId) {
		send(List.of(recipientId), task, title, dueLine(task), actorId);
	}

	void changesRequested(Task task, UUID actorId) {
		send(List.of(task.getOwnerId()), task, "Việc bị trả lại: " + task.getTitle(),
			"Nhận xét: " + task.getReviewComment(), actorId);
	}

	void cancelled(Task task, Collection<UUID> collaboratorIds, UUID actorId) {
		send(participants(task, collaboratorIds), task, "Việc đã bị hủy: " + task.getTitle(),
			"Lý do: " + task.getCancelReason(), actorId);
	}

	void commented(Task task, Collection<UUID> collaboratorIds, String authorName, String comment, UUID actorId) {
		Set<UUID> recipients = new LinkedHashSet<>();
		recipients.add(task.getAssignerId());
		recipients.addAll(participants(task, collaboratorIds));
		send(recipients, task, authorName + " bình luận: " + task.getTitle(), excerpt(comment), actorId);
	}

	void dueSoon(Task task, Collection<UUID> recipients) {
		send(recipients, task, "Việc sắp đến hạn: " + task.getTitle(), dueLine(task), null);
	}

	void overdue(Task task, Collection<UUID> recipients) {
		send(recipients, task, "Việc quá hạn: " + task.getTitle(), dueLine(task), null);
	}

	static String excerpt(String text) {
		if (text.length() <= EXCERPT_MAX) {
			return text;
		}
		int end = Character.isHighSurrogate(text.charAt(EXCERPT_MAX - 1)) ? EXCERPT_MAX - 1 : EXCERPT_MAX;
		return text.substring(0, end) + "…";
	}

	private void scheduleChanged(Collection<UUID> told, Task task, TaskBefore before, String why, UUID actorId) {
		boolean startChanged = !task.getStartAt().equals(before.startAt());
		if (!task.getDueAt().equals(before.dueAt())) {
			String start = startChanged ? "Bắt đầu: " + DateText.dateTime(task.getStartAt()) + ". " : "";
			send(told, task, "Hạn việc " + task.getTitle() + " đổi thành " + DateText.dateTime(task.getDueAt()),
				start + why, actorId);
		}
		else if (startChanged) {
			send(told, task, "Thời điểm bắt đầu việc " + task.getTitle() + " đổi thành "
				+ DateText.dateTime(task.getStartAt()), why, actorId);
		}
		if (before.prerequisitesChanged()) {
			send(told, task, "Việc tiền đề của " + task.getTitle() + " đã thay đổi", why, actorId);
		}
	}

	private void send(Collection<UUID> recipients, Task task, String title, String body, UUID actorId) {
		notifier.notify(recipients, new Notice(task.getClubId(), NotificationCategory.TASK, title, body,
			NotificationTarget.task(task.getClubId(), task.getId()), actorId));
	}

	private void sendWithoutTarget(Collection<UUID> recipients, Task task, String title, String body, UUID actorId) {
		notifier.notify(recipients,
			new Notice(task.getClubId(), NotificationCategory.TASK, title, body, null, actorId));
	}

	private static Set<UUID> participants(Task task, Collection<UUID> collaboratorIds) {
		Set<UUID> ids = new LinkedHashSet<>();
		ids.add(task.getOwnerId());
		ids.addAll(collaboratorIds);
		return ids;
	}

	private static Set<UUID> without(Collection<UUID> ids, Collection<UUID> excluded) {
		Set<UUID> kept = new LinkedHashSet<>(ids);
		kept.removeAll(excluded);
		return kept;
	}

	private static String dueLine(Task task) {
		return "Hạn: " + DateText.dateTime(task.getDueAt()) + ".";
	}

}
