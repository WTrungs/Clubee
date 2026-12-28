package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.event.api.EventDutyScope;
import com.clubee.server.modules.event.api.EventLifecycle;
import com.clubee.server.modules.org.api.PositionInfo;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import com.clubee.server.modules.roster.entity.BacklogAction;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.task.api.MemberTaskDetail;
import com.clubee.server.modules.task.api.MemberTaskDetail.Progress;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BacklogContextTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID REF = UUID.randomUUID();

	private static final UUID SCOPE = UUID.randomUUID();

	private static final UUID FORMER = UUID.randomUUID();

	private static final UUID OTHER = UUID.randomUUID();

	@Test
	void tasksStayOpenWhileTheFormerMemberStillHoldsThem() {
		assertOpen(BacklogKind.TASK, task(FORMER, OTHER, Progress.OPEN, null), null);
		assertOpen(BacklogKind.TASK_REVIEW, task(OTHER, FORMER, Progress.OPEN, SCOPE), EventLifecycle.OPEN);
	}

	@Test
	void tasksSettleOnceFinishedLockedOrHandedOver() {
		assertSettled(BacklogKind.TASK, null, null, "Việc đã hủy.");
		assertSettled(BacklogKind.TASK, task(FORMER, OTHER, Progress.CANCELLED, null), null, "Việc đã hủy.");
		assertSettled(BacklogKind.TASK_REVIEW, task(OTHER, FORMER, Progress.DONE, null), null, "Việc đã hoàn thành.");
		assertSettled(BacklogKind.TASK, task(FORMER, OTHER, Progress.OPEN, SCOPE), EventLifecycle.CLOSED,
			"Sự kiện đã đóng nên việc chỉ còn để tra cứu.");
		assertSettled(BacklogKind.TASK, task(FORMER, OTHER, Progress.OPEN, SCOPE), EventLifecycle.CANCELLED,
			"Sự kiện đã hủy nên việc chỉ còn để tra cứu.");
		assertSettled(BacklogKind.TASK, task(OTHER, FORMER, Progress.OPEN, null), null,
			"Việc đã được giao cho Lê Thị Mẫu.");
		assertSettled(BacklogKind.TASK_REVIEW, task(FORMER, OTHER, Progress.OPEN, null), null,
			"Lê Thị Mẫu đã nhận nghiệm thu việc này.");
	}

	@Test
	void standingPositionsSettleWithTheirDepartmentOrTerm() {
		assertThat(noteOf(standing(false, false), null, null)).isNull();
		assertThat(noteOf(standing(true, false), null, null)).isEqualTo("Ban đã đóng.");
		assertThat(noteOf(standing(false, true), null, null)).isEqualTo("Nhiệm kỳ của chức vụ này đã kết thúc.");
		assertThat(noteOf(null, null, null)).isEqualTo("Không còn chức vụ này.");
	}

	@Test
	void eventPositionsSettleWithTheirEventOrANewHolder() {
		PositionInfo lead = new PositionInfo(REF, PositionRole.EVENT_LEAD, "Trưởng BTC", null, false, false, SCOPE);

		assertThat(noteOf(lead, EventLifecycle.OPEN, null)).isNull();
		assertThat(noteOf(lead, EventLifecycle.CLOSED, null)).isEqualTo("Sự kiện đã đóng.");
		assertThat(noteOf(lead, EventLifecycle.CANCELLED, null)).isEqualTo("Sự kiện đã hủy.");
		assertThat(noteOf(lead, EventLifecycle.OPEN, OTHER)).isEqualTo("Lê Thị Mẫu đã giữ vai trò này.");
	}

	@Test
	void loansSettleWhenTheAssetIsBack() {
		BacklogItem item = item(BacklogKind.ASSET_LOAN);

		assertThat(context(null, null, loan(true), null, null).settledNote(item)).isNull();
		assertThat(context(null, null, loan(false), null, null).settledNote(item)).isEqualTo("Tài sản đã được nhận trả.");
		assertThat(context(null, null, loan(true), null, null).title(item)).isEqualTo("2 Đàn Guitar");
	}

	@Test
	void actionsDependOnKindStateAndAppointmentBlock() {
		BacklogContext openPosition = context(null, standing(false, false), null, null, null);
		BacklogContext openTask = context(task(FORMER, OTHER, Progress.OPEN, null), null, null, null, null);

		assertThat(BacklogViews.actionsOf(item(BacklogKind.TASK), openTask, null)).containsExactly(BacklogAction.REASSIGN);
		assertThat(BacklogViews.actionsOf(item(BacklogKind.POSITION), openPosition, null))
			.containsExactly(BacklogAction.APPOINT, BacklogAction.DISMISS);
		assertThat(BacklogViews.actionsOf(item(BacklogKind.POSITION), openPosition, ErrorCode.TERM_OVERDUE))
			.containsExactly(BacklogAction.DISMISS);
		assertThat(BacklogViews.actionsOf(item(BacklogKind.ASSET_LOAN), context(null, null, loan(true), null, null), null))
			.isEmpty();
		BacklogItem dismissed = item(BacklogKind.POSITION);
		dismissed.resolve(BacklogAction.DISMISS, null, "Không cần thay.", OTHER, Instant.EPOCH);
		assertThat(BacklogViews.actionsOf(dismissed, openPosition, null)).isEmpty();
	}

	private static void assertOpen(BacklogKind kind, MemberTaskDetail task, EventLifecycle lifecycle) {
		assertThat(context(task, null, null, lifecycle, null).isOpen(item(kind))).isTrue();
	}

	private static void assertSettled(BacklogKind kind, MemberTaskDetail task, EventLifecycle lifecycle, String note) {
		BacklogContext context = context(task, null, null, lifecycle, null);

		assertThat(context.settledNote(item(kind))).isEqualTo(note);
		assertThat(context.isOpen(item(kind))).isFalse();
	}

	private static String noteOf(PositionInfo position, EventLifecycle lifecycle, UUID leadId) {
		return context(null, position, null, lifecycle, leadId).settledNote(item(BacklogKind.POSITION));
	}

	private static BacklogContext context(MemberTaskDetail task, PositionInfo position, MemberLoan loan,
		EventLifecycle lifecycle, UUID leadId) {
		return new BacklogContext(task == null ? Map.of() : Map.of(REF, task),
			position == null ? Map.of() : Map.of(REF, position), loan == null ? Map.of() : Map.of(REF, loan),
			lifecycle == null ? Map.of()
				: Map.of(SCOPE, new EventDutyScope(SCOPE, CLUB, SCOPE, "Đêm nhạc", null, lifecycle, leadId)),
			Map.of(OTHER, new PersonRefResponse(OTHER, "Lê Thị Mẫu")));
	}

	private static MemberTaskDetail task(UUID ownerId, UUID assignerId, Progress progress, UUID scopeId) {
		return new MemberTaskDetail(REF, "Thuê loa", ownerId, assignerId, "IN_PROGRESS", progress, Instant.EPOCH, false,
			scopeId);
	}

	private static PositionInfo standing(boolean departmentClosed, boolean termEnded) {
		return new PositionInfo(REF, PositionRole.TREASURER, "Thủ quỹ", null, departmentClosed, termEnded, CLUB);
	}

	private static MemberLoan loan(boolean onLoan) {
		return new MemberLoan(REF, "Đàn Guitar", 2, LocalDate.EPOCH, onLoan, false);
	}

	private static BacklogItem item(BacklogKind kind) {
		return BacklogItem.of(CLUB, UUID.randomUUID(), FORMER, kind, REF);
	}

}
