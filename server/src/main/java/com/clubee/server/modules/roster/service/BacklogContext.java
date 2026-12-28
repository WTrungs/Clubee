package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.task.api.MemberTaskDetail;
import java.util.Map;
import java.util.UUID;

record BacklogContext(
	Map<UUID, MemberTaskDetail> tasks,
	Map<UUID, PositionInfo> positions,
	Map<UUID, MemberLoan> loans,
	Map<UUID, EventDutyScope> scopes,
	Map<UUID, PersonRefResponse> people) {

	static boolean isTask(BacklogItem item) {
		return item.getKind() == BacklogKind.TASK || item.getKind() == BacklogKind.TASK_REVIEW;
	}

	MemberTaskDetail task(BacklogItem item) {
		return isTask(item) ? tasks.get(item.getRefId()) : null;
	}

	PositionInfo position(BacklogItem item) {
		return item.getKind() == BacklogKind.POSITION ? positions.get(item.getRefId()) : null;
	}

	MemberLoan loan(BacklogItem item) {
		return item.getKind() == BacklogKind.ASSET_LOAN ? loans.get(item.getRefId()) : null;
	}

	EventDutyScope scope(UUID scopeId) {
		return scopeId == null ? null : scopes.get(scopeId);
	}

	PersonRefResponse person(UUID accountId) {
		return people.getOrDefault(accountId, new PersonRefResponse(accountId, MemberContext.UNKNOWN_PERSON));
	}

	boolean isOpen(BacklogItem item) {
		return !item.isResolved() && settledNote(item) == null;
	}

	String settledNote(BacklogItem item) {
		return switch (item.getKind()) {
			case ASSET_LOAN -> loanNote(loan(item));
			case TASK, TASK_REVIEW -> taskNote(item, task(item));
			case POSITION -> positionNote(position(item));
		};
	}

	String title(BacklogItem item) {
		if (isTask(item)) {
			MemberTaskDetail task = task(item);
			return task == null ? "" : task.title();
		}
		if (item.getKind() == BacklogKind.ASSET_LOAN) {
			MemberLoan loan = loan(item);
			return loan == null ? "" : loan.title();
		}
		PositionInfo position = position(item);
		return position == null ? "" : titleOf(position);
	}

	private String titleOf(PositionInfo position) {
		EventDutyScope scope = scope(position.scopeId());
		return position.role() == PositionRole.SUBCOMMITTEE_LEAD && scope != null
			? "Trưởng tiểu ban " + scope.subcommitteeName() : position.title();
	}

	private static String loanNote(MemberLoan loan) {
		return loan != null && loan.onLoan() ? null : "Tài sản đã được nhận trả.";
	}

	private String taskNote(BacklogItem item, MemberTaskDetail task) {
		if (task == null || task.progress() == MemberTaskDetail.Progress.CANCELLED) {
			return "Việc đã hủy.";
		}
		if (task.progress() == MemberTaskDetail.Progress.DONE) {
			return "Việc đã hoàn thành.";
		}
		EventDutyScope scope = scope(task.scopeId());
		if (scope != null && scope.lifecycle() == EventLifecycle.CLOSED) {
			return "Sự kiện đã đóng nên việc chỉ còn để tra cứu.";
		}
		if (scope != null && scope.lifecycle() == EventLifecycle.CANCELLED) {
			return "Sự kiện đã hủy nên việc chỉ còn để tra cứu.";
		}
		if (item.getKind() == BacklogKind.TASK) {
			return task.ownerId().equals(item.getFormerMemberId()) ? null
				: "Việc đã được giao cho " + person(task.ownerId()).fullName() + ".";
		}
		return task.assignerId().equals(item.getFormerMemberId()) ? null
			: person(task.assignerId()).fullName() + " đã nhận nghiệm thu việc này.";
	}

	private String positionNote(PositionInfo position) {
		if (position == null) {
			return "Không còn chức vụ này.";
		}
		if (position.standing()) {
			if (position.departmentClosed()) {
				return "Ban đã đóng.";
			}
			return position.termEnded() ? "Nhiệm kỳ của chức vụ này đã kết thúc." : null;
		}
		EventDutyScope scope = scope(position.scopeId());
		if (scope == null || scope.lifecycle() == EventLifecycle.CLOSED) {
			return "Sự kiện đã đóng.";
		}
		if (scope.lifecycle() == EventLifecycle.CANCELLED) {
			return "Sự kiện đã hủy.";
		}
		return scope.leadAccountId() == null ? null
			: person(scope.leadAccountId()).fullName() + " đã giữ vai trò này.";
	}

}
