package com.clubee.server.modules.task.service;

import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.task.dto.TaskScopeRef;
import com.clubee.server.modules.task.entity.Task;
import java.util.Map;
import java.util.UUID;

record TaskScopes(Map<UUID, ClubDepartment> departments, Map<UUID, EventDutyScope> events) {

	static String departmentLabel(String name) {
		return "Ban " + name;
	}

	static String subcommitteeLabel(String name) {
		return "Tiểu ban " + name;
	}

	TaskScopeRef refOf(Task task) {
		return switch (task.getScopeType()) {
			case CLUB -> new TaskScopeRef("CLUB", task.getClubId(), "Toàn CLB", null, null);
			case DEPARTMENT -> new TaskScopeRef("DEPARTMENT", task.getScopeId(),
				departments.containsKey(task.getScopeId())
					? departmentLabel(departments.get(task.getScopeId()).name()) : "Ban không còn tồn tại",
				null, null);
			case EVENT, SUBCOMMITTEE -> eventRefOf(task);
		};
	}

	boolean isActiveDepartment(UUID departmentId) {
		return departments.containsKey(departmentId) && !departments.get(departmentId).closed();
	}

	UUID eventIdOf(Task task) {
		EventDutyScope scope = eventScopeOf(task);
		return scope == null ? null : scope.eventId();
	}

	boolean ledBy(Task task, UUID accountId) {
		EventDutyScope scope = eventScopeOf(task);
		if (scope == null) {
			return false;
		}
		EventDutyScope event = events.get(scope.eventId());
		return accountId.equals(scope.leadAccountId()) || event != null && accountId.equals(event.leadAccountId());
	}

	String lockReasonOf(Task task) {
		EventDutyScope scope = eventScopeOf(task);
		if (scope == null || scope.lifecycle() == EventLifecycle.OPEN) {
			return null;
		}
		return scope.lifecycle() == EventLifecycle.CLOSED ? "Sự kiện đã đóng nên công việc chỉ xem được."
			: "Sự kiện đã hủy nên công việc chỉ xem được.";
	}

	boolean isLocked(Task task) {
		return lockReasonOf(task) != null;
	}

	private EventDutyScope eventScopeOf(Task task) {
		return task.getScopeType().ofEvent() ? events.get(task.getScopeId()) : null;
	}

	private TaskScopeRef eventRefOf(Task task) {
		EventDutyScope scope = events.get(task.getScopeId());
		if (scope == null) {
			return new TaskScopeRef(task.getScopeType().name(), task.getScopeId(), "", null, null);
		}
		return new TaskScopeRef(task.getScopeType().name(), scope.scopeId(),
			scope.subcommitteeName() == null ? scope.eventName() : subcommitteeLabel(scope.subcommitteeName()),
			scope.eventId(), scope.eventName());
	}

}
