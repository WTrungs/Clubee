package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.StandingAppointments;
import com.clubee.server.modules.roster.dto.BacklogItemResponse;
import com.clubee.server.modules.roster.dto.BacklogItemResponse.LoanView;
import com.clubee.server.modules.roster.dto.BacklogItemResponse.PositionView;
import com.clubee.server.modules.roster.dto.BacklogItemResponse.Resolution;
import com.clubee.server.modules.roster.dto.BacklogItemResponse.TaskView;
import com.clubee.server.modules.roster.entity.BacklogAction;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.entity.BacklogStatus;
import com.clubee.server.modules.task.api.MemberTaskDetail;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BacklogViews {

	private static final String CLUB_SCOPE = "Toàn CLB";

	private static final Map<ErrorCode, String> BLOCK_REASONS = Map.of(
		ErrorCode.FORBIDDEN, "Chức vụ của bạn không được gán chức vụ thường trực theo role của CLB.",
		ErrorCode.HANDOVER_IN_PROGRESS,
		"CLB đang bàn giao nhiệm kỳ nên chưa chỉ định chức vụ thường trực; người mới ghi ở kết quả bầu.",
		ErrorCode.TERM_OVERDUE,
		"Nhiệm kỳ đã quá ngày kết thúc nên chưa chỉ định chức vụ thường trực; hãy bàn giao sang nhiệm kỳ mới.",
		ErrorCode.NO_RUNNING_TERM, "CLB chưa có nhiệm kỳ đang chạy.",
		ErrorCode.LEVEL_TOO_HIGH, "Chỉ chỉ định được role có cấp thấp hơn cấp của bạn.",
		ErrorCode.ROLE_MISSING, "Role của chức vụ này đã được lưu trữ nên không chỉ định người mới được.");

	private final StandingAppointments appointments;

	List<BacklogItemResponse> toResponses(RosterViewer viewer, List<BacklogItem> items, BacklogContext context) {
		Map<UUID, ErrorCode> blocks = blocksOf(viewer, items, context);
		return items.stream()
			.map(item -> toResponse(viewer, item, context, blocks.get(item.getRefId())))
			.toList();
	}

	Map<UUID, ErrorCode> blocksOf(RosterViewer viewer, List<BacklogItem> items, BacklogContext context) {
		return appointments.blocksOf(viewer.clubId(), viewer.accountId(), items.stream()
			.filter(item -> item.getKind() == BacklogKind.POSITION && context.isOpen(item))
			.map(BacklogItem::getRefId)
			.toList());
	}

	static List<BacklogAction> actionsOf(BacklogItem item, BacklogContext context, ErrorCode block) {
		if (!context.isOpen(item) || item.getKind() == BacklogKind.ASSET_LOAN) {
			return List.of();
		}
		if (item.getKind() != BacklogKind.POSITION) {
			return List.of(BacklogAction.REASSIGN);
		}
		return block == null ? List.of(BacklogAction.APPOINT, BacklogAction.DISMISS) : List.of(BacklogAction.DISMISS);
	}

	static String reasonOf(ErrorCode block) {
		return BLOCK_REASONS.get(block);
	}

	private static BacklogItemResponse toResponse(RosterViewer viewer, BacklogItem item, BacklogContext context,
		ErrorCode block) {
		boolean open = context.isOpen(item);
		return new BacklogItemResponse(item.getId(), item.getKind(), context.person(item.getFormerMemberId()),
			open ? BacklogStatus.OPEN : BacklogStatus.RESOLVED, context.title(item), taskView(item, context),
			positionView(viewer, item, context), loanView(context.loan(item)), resolutionOf(item, context),
			item.isResolved() ? null : context.settledNote(item), block == null ? null : reasonOf(block),
			item.getCreatedAt(), actionsOf(item, context, block), item.getVersion(), open);
	}

	private static TaskView taskView(BacklogItem item, BacklogContext context) {
		MemberTaskDetail task = context.task(item);
		if (task == null) {
			return null;
		}
		EventDutyScope scope = context.scope(task.scopeId());
		String scopeName = scope == null ? CLUB_SCOPE
			: scope.subcommitteeName() == null ? scope.eventName() : "Tiểu ban " + scope.subcommitteeName();
		return new TaskView(scopeName, scope == null ? null : scope.eventName(), task.status(), task.dueAt(),
			task.overdue(),
			context.person(item.getKind() == BacklogKind.TASK ? task.assignerId() : task.ownerId()));
	}

	private static PositionView positionView(RosterViewer viewer, BacklogItem item, BacklogContext context) {
		PositionInfo position = context.position(item);
		if (position == null) {
			return null;
		}
		if (position.standing()) {
			return new PositionView(position.role(), position.departmentName() == null ? viewer.club().name()
				: "Ban " + position.departmentName(), null);
		}
		EventDutyScope scope = context.scope(position.scopeId());
		if (scope == null) {
			return new PositionView(position.role(), "", null);
		}
		return new PositionView(position.role(), scope.subcommitteeName() == null ? scope.eventName()
			: "Tiểu ban " + scope.subcommitteeName(), scope.eventName());
	}

	private static LoanView loanView(MemberLoan loan) {
		return loan == null ? null : new LoanView(loan.id(), loan.dueOn(), loan.overdue());
	}

	private static Resolution resolutionOf(BacklogItem item, BacklogContext context) {
		return !item.isResolved() ? null : new Resolution(item.getResolutionAction(),
			item.getResolutionPersonId() == null ? null : context.person(item.getResolutionPersonId()),
			item.getResolutionReason(), context.person(item.getResolvedBy()), item.getResolvedAt());
	}

}
