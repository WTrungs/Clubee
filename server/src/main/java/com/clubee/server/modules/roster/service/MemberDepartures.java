package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.asset.api.MemberLoan;
import com.clubee.server.modules.asset.api.MemberLoans;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.EventPosition;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.roster.entity.BacklogItem;
import com.clubee.server.modules.roster.entity.BacklogKind;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import com.clubee.server.modules.roster.repository.BacklogItemRepository;
import com.clubee.server.modules.task.api.MemberTask;
import com.clubee.server.modules.task.api.MemberTasks;
import com.clubee.server.modules.term.api.HandoverAppointees;
import com.clubee.server.modules.term.api.TermApi;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberDepartures {

	private static final String LOAN_REJECTED = "Người mượn đã rời CLB.";

	static final Set<PositionRole> LEAD_ROLES = Set.of(PositionRole.EVENT_LEAD, PositionRole.SUBCOMMITTEE_LEAD);

	private final MembershipLedger ledger;

	private final StandingPositions positions;

	private final MemberEventDuties duties;

	private final MemberTasks tasks;

	private final MemberLoans loans;

	private final LeaveRequests leaveRequests;

	private final BacklogItemRepository backlog;

	private final MemberAudit audit;

	private final HandoverAppointees appointees;

	private final TermApi terms;

	private final Clock clock;

	void requireLocked(MembershipRecord member, Set<UUID> lockedClubs, String detailKey) {
		if (!lockedClubs.containsAll(duties.hostClubsOf(member.clubId(), member.accountId()))) {
			throw new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail(detailKey);
		}
	}

	MembershipRecord remove(MembershipRecord member, String fullName, MembershipChange change) {
		UUID clubId = member.clubId();
		UUID accountId = member.accountId();
		String ending = Reasons.fitted("Bị đưa ra khỏi CLB: " + change.reason());
		List<BacklogItem> left = belongingsOf(member);
		boolean administers = positions.administers(clubId, accountId);
		duties.withdraw(clubId, accountId, change.actorId(), ending);
		positions.revokeAll(clubId, accountId, change.actorId(), ending);
		MembershipRecord removed = ledger.leave(member.id(), MembershipExit.REMOVED, change);
		if (administers && !positions.governed(clubId)) {
			throw new BusinessException(ErrorCode.LAST_PRESIDENT)
				.withDetail("error.member.lastPresident", fullName, lastPresidentHint(clubId));
		}
		left.forEach(backlog::saveAndFlush);
		loans.rejectPendingOf(clubId, accountId, change.actorId(), LOAN_REJECTED);
		leaveRequests.closePending(member.id(), LeaveRequestStatus.CLOSED, change.actorId(),
			"Thành viên đã bị đưa ra khỏi CLB.");
		audit.statusChanged(removed, change.actorId(), member.status(), change.reason());
		return removed;
	}

	MembershipRecord resign(MembershipRecord member, MembershipChange change) {
		duties.withdraw(member.clubId(), member.accountId(), change.actorId(), "Đã tự rời CLB.");
		MembershipRecord resigned = ledger.leave(member.id(), MembershipExit.RESIGNED, change);
		loans.rejectPendingOf(member.clubId(), member.accountId(), change.actorId(), LOAN_REJECTED);
		leaveRequests.closePending(member.id(), LeaveRequestStatus.WITHDRAWN, change.actorId(),
			"Người gửi đã rời CLB.");
		audit.statusChanged(resigned, change.actorId(), member.status(), change.reason());
		return resigned;
	}

	private List<BacklogItem> belongingsOf(MembershipRecord member) {
		UUID clubId = member.clubId();
		UUID accountId = member.accountId();
		List<BacklogItem> items = new ArrayList<>();
		positions.findOpen(clubId).stream()
			.filter(position -> position.accountId().equals(accountId))
			.map(StandingPosition::id)
			.forEach(id -> items.add(item(member, BacklogKind.POSITION, id)));
		positions.openEventPositionsOf(clubId, accountId).stream()
			.filter(position -> LEAD_ROLES.contains(position.role()))
			.map(EventPosition::id)
			.forEach(id -> items.add(item(member, BacklogKind.POSITION, id)));
		for (MemberTask task : tasks.activeInClub(clubId, accountId)) {
			if (task.ownerId().equals(accountId)) {
				items.add(item(member, BacklogKind.TASK, task.id()));
			}
			if (task.assignerId().equals(accountId)) {
				items.add(item(member, BacklogKind.TASK_REVIEW, task.id()));
			}
		}
		loans.onLoanOf(clubId, accountId).stream()
			.map(MemberLoan::id)
			.forEach(id -> items.add(item(member, BacklogKind.ASSET_LOAN, id)));
		return items;
	}

	private String lastPresidentHint(UUID clubId) {
		if (appointees.findOpen(clubId).isPresent()) {
			return "CLB đang bàn giao: Chủ nhiệm mới ghi ở kết quả bầu và nhận chức khi bàn giao hoàn tất.";
		}
		boolean overdue = terms.findCurrent(clubId)
			.filter(term -> LocalDate.now(clock).isAfter(term.endOn()))
			.isPresent();
		return overdue
			? "Nhiệm kỳ đã quá ngày kết thúc: bắt đầu bàn giao ở trang Nhiệm kỳ (khai báo nhiệm kỳ mới nếu chưa có) rồi ghi Chủ nhiệm mới ở kết quả bầu."
			: "Gán thêm người giữ role có quyền Sửa role và Gán chức vụ (ví dụ Phó chủ nhiệm) trước ngày chuyển giao.";
	}

	private static BacklogItem item(MembershipRecord member, BacklogKind kind, UUID refId) {
		return BacklogItem.of(member.clubId(), member.id(), member.accountId(), kind, refId);
	}

	static MembershipChange change(UUID actorId, String reason, Clock clock) {
		return new MembershipChange(actorId, reason, clock.instant(), LocalDate.now(clock));
	}

}
