package com.clubee.server.modules.task.service;

import com.clubee.server.modules.task.dto.TaskTimelineResponse.TimelineTaskItem;
import com.clubee.server.modules.task.entity.TaskStatus;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

record TimelineFilter(String label, Set<TaskStatus> statuses, UUID ownerId, boolean overdueOnly) {

	static Optional<TimelineFilter> of(String status, UUID ownerId, boolean overdueOnly) {
		if ("OPEN".equals(status)) {
			return Optional.of(new TimelineFilter("Còn làm", TaskStatus.OPEN, ownerId, overdueOnly));
		}
		if ("ALL".equals(status)) {
			return Optional.of(new TimelineFilter("Tất cả", EnumSet.allOf(TaskStatus.class), ownerId, overdueOnly));
		}
		return Arrays.stream(TaskStatus.values())
			.filter(candidate -> candidate.name().equals(status))
			.findFirst()
			.map(only -> new TimelineFilter(TimelineDocument.labelOf(only), Set.of(only), ownerId, overdueOnly));
	}

	boolean keeps(TimelineTaskItem task) {
		return statuses.contains(TaskStatus.valueOf(task.status()))
			&& (ownerId == null || ownerId.equals(task.owner().id()))
			&& (!overdueOnly || task.overdue());
	}

}
