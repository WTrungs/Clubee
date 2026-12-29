package com.clubee.server.modules.task.service;

import com.clubee.server.common.export.ExportDocument;
import com.clubee.server.common.export.ExportFill;
import com.clubee.server.common.export.ExportLayout;
import com.clubee.server.common.export.ExportSheet;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.task.dto.TaskTimelineResponse;
import com.clubee.server.modules.task.dto.TaskTimelineResponse.TimelineTaskItem;
import com.clubee.server.modules.task.entity.TaskStatus;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

final class TimelineDocument {

	private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd/MM");

	private static final List<String> FIXED_COLUMNS = List.of(
		"Việc", "Phạm vi", "Người chính", "Trạng thái", "Bắt đầu", "Hạn", "Việc tiền đề");

	private static final List<Integer> FIXED_WIDTHS = List.of(36, 24, 22, 20, 18, 18, 30);

	private static final int DAY_WIDTH = 6;

	private static final int OVERDUE_FILL = 0xFCA5A5;

	private static final Map<TaskStatus, String> LABELS = Map.of(
		TaskStatus.ASSIGNED, "Mới giao",
		TaskStatus.IN_PROGRESS, "Đang làm",
		TaskStatus.PENDING_REVIEW, "Chờ nghiệm thu",
		TaskStatus.DONE, "Hoàn thành",
		TaskStatus.CANCELLED, "Đã hủy");

	private static final Map<TaskStatus, Integer> FILLS = Map.of(
		TaskStatus.ASSIGNED, 0xBFDBFE,
		TaskStatus.IN_PROGRESS, 0xC4B5FD,
		TaskStatus.PENDING_REVIEW, 0xFDE68A,
		TaskStatus.DONE, 0xBBF7D0,
		TaskStatus.CANCELLED, 0xE2E8F0);

	private TimelineDocument() {
	}

	static String labelOf(TaskStatus status) {
		return LABELS.get(status);
	}

	static ExportDocument of(TaskTimelineResponse timeline, TimelineFilter filter, String clubName) {
		List<LocalDate> days = timeline.from().datesUntil(timeline.to().plusDays(1)).toList();
		Map<UUID, String> titles = timeline.tasks().stream()
			.collect(Collectors.toMap(TimelineTaskItem::id, TimelineTaskItem::title));
		List<TimelineTaskItem> tasks = timeline.tasks().stream().filter(filter::keeps).toList();

		List<String> columns = new ArrayList<>(FIXED_COLUMNS);
		List<Integer> widths = new ArrayList<>(FIXED_WIDTHS);
		for (LocalDate day : days) {
			columns.add(DAY_LABEL.format(day));
			widths.add(DAY_WIDTH);
		}
		List<List<Object>> rows = new ArrayList<>();
		List<ExportFill> fills = new ArrayList<>();
		for (TimelineTaskItem task : tasks) {
			fills.addAll(fillsOf(task, rows.size(), days));
			rows.add(rowOf(task, titles, days.size()));
		}
		return new ExportDocument(
			"Timeline công việc",
			clubName + " · " + timeline.scope().name(),
			List.of(
				"Từ " + DateText.date(timeline.from()) + " đến " + DateText.date(timeline.to()),
				"Bộ lọc: " + describe(filter, timeline),
				"Ô tô màu là ngày nằm trong khoảng từ bắt đầu tới hạn; màu đỏ là việc quá hạn."),
			"timeline-cong-viec",
			List.of(new ExportSheet("Timeline", columns, rows, new ExportLayout(widths, fills))));
	}

	private static List<Object> rowOf(TimelineTaskItem task, Map<UUID, String> titles, int days) {
		List<Object> row = new ArrayList<>(List.of(
			task.title(),
			task.scopeName(),
			task.owner().fullName(),
			labelOf(TaskStatus.valueOf(task.status())) + (task.overdue() ? ", quá hạn" : ""),
			DateText.dateTime(task.startAt()),
			DateText.dateTime(task.dueAt()),
			task.prerequisiteIds().stream().map(titles::get).filter(Objects::nonNull)
				.collect(Collectors.joining("; "))));
		for (int day = 0; day < days; day++) {
			row.add("");
		}
		return row;
	}

	private static List<ExportFill> fillsOf(TimelineTaskItem task, int row, List<LocalDate> days) {
		LocalDate first = DateText.dayOf(task.startAt());
		LocalDate last = DateText.dayOf(task.dueAt());
		int color = task.overdue() ? OVERDUE_FILL : FILLS.get(TaskStatus.valueOf(task.status()));
		List<ExportFill> fills = new ArrayList<>();
		for (int index = 0; index < days.size(); index++) {
			LocalDate day = days.get(index);
			if (!day.isBefore(first) && !day.isAfter(last)) {
				fills.add(new ExportFill(row, FIXED_COLUMNS.size() + index, color));
			}
		}
		return fills;
	}

	private static String describe(TimelineFilter filter, TaskTimelineResponse timeline) {
		List<String> parts = new ArrayList<>(List.of(filter.label()));
		timeline.tasks().stream()
			.map(TimelineTaskItem::owner)
			.filter(owner -> owner.id().equals(filter.ownerId()))
			.findFirst()
			.ifPresent(owner -> parts.add("người chính " + owner.fullName()));
		if (filter.overdueOnly()) {
			parts.add("chỉ việc quá hạn");
		}
		return String.join(", ", parts);
	}

}
