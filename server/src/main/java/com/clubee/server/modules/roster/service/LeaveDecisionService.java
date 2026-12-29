package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.LeaveDecisionRequest;
import com.clubee.server.modules.roster.dto.LeaveRequestResponse;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LeaveDecisionService {

	private static final int DEFAULT_SIZE = 20;

	private static final String DECIDED = "DECIDED";

	private static final String APPROVE = "APPROVE";

	private static final String REJECT = "REJECT";

	private final RosterGate gate;

	private final LeaveRequestRepository requests;

	private final LeaveRequests leaveRequests;

	private final LeaveRules rules;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final RosterPeople people;

	private final MemberNotices notices;

	private final MemberAudit audit;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<LeaveRequestResponse> list(String clubId, UUID accountId, String status, int page, int size) {
		RosterViewer viewer = gate.enter(clubId, accountId);
		RosterGate.require(viewer, Permission.MEM_05, "error.leave.forbidden.view");
		List<LeaveRequest> rows = DECIDED.equals(status)
			? requests.findByClubIdAndStatusNotOrderByDecidedAtDescIdAsc(viewer.clubId(), LeaveRequestStatus.PENDING)
			: requests.findByClubIdAndStatusOrderByCreatedAtAscIdAsc(viewer.clubId(), LeaveRequestStatus.PENDING);
		PageResponse<LeaveRequest> slice = Pages.slice(rows, page, size, DEFAULT_SIZE, Function.identity());
		Map<UUID, MembershipRecord> members = records
			.findByPeople(viewer.clubId(), slice.content().stream().map(LeaveRequest::getAccountId).toList())
			.stream()
			.collect(Collectors.toMap(MembershipRecord::id, Function.identity()));
		return new PageResponse<>(
			leaveRequests.toResponses(viewer.clubId(), slice.content(), members, accountId, true), slice.page(),
			slice.size(), slice.totalElements(), slice.totalPages());
	}

	@Transactional
	public LeaveRequestResponse decide(String clubId, UUID actorId, String requestId, LeaveDecisionRequest request) {
		RosterViewer viewer = gate.enterForWrite(clubId, actorId);
		RosterGate.require(viewer, Permission.MEM_05, "error.leave.forbidden.decide");
		LeaveRequest leave = QueryParams.uuid(requestId)
			.flatMap(id -> requests.findByIdAndClubId(id, viewer.clubId()))
			.orElseThrow(() -> new BusinessException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
		MembershipRecord member = records.find(viewer.clubId(), leave.getMembershipId())
			.orElseThrow(() -> new BusinessException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
		if (!APPROVE.equals(request.action()) && !REJECT.equals(request.action())) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.validation.action");
		}
		RosterGate.requireVersion(request.version(), leave.getVersion(), "error.leave.versionConflict");
		if (!leave.isPending()) {
			throw new BusinessException(ErrorCode.REQUEST_CLOSED);
		}
		if (viewer.is(leave.getAccountId())) {
			throw new BusinessException(ErrorCode.SELF_TRANSITION).withDetail("error.leave.selfDecision");
		}
		MembershipRecord current = REJECT.equals(request.action()) ? reject(viewer, leave, member, request.note())
			: approve(viewer, leave, member);
		return leaveRequests.toResponse(requests.saveAndFlush(leave), current, actorId, true);
	}

	private MembershipRecord reject(RosterViewer viewer, LeaveRequest leave, MembershipRecord member, String value) {
		String note = Reasons.require(value, "note", "error.leave.validation.note");
		leave.close(LeaveRequestStatus.REJECTED, viewer.accountId(), Instant.now(clock), note);
		notices.leaveRejected(viewer.club(), leave.getAccountId(), note, viewer.accountId());
		return member;
	}

	private MembershipRecord approve(RosterViewer viewer, LeaveRequest leave, MembershipRecord member) {
		String fullName = people.of(member.accountId()).fullName();
		if (member.status() != MemberStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.leave.noLongerActive", fullName);
		}
		rules.requireFree(member, fullName);
		MembershipRecord onLeave = ledger.changeStatus(member.id(), MemberStatus.ON_LEAVE,
			MemberDepartures.change(viewer.accountId(), leave.getReason(), clock));
		audit.statusChanged(onLeave, viewer.accountId(), member.status(), leave.getReason());
		leave.close(LeaveRequestStatus.APPROVED, viewer.accountId(), Instant.now(clock), null);
		notices.leaveApproved(viewer.club(), leave.getAccountId(), viewer.accountId());
		return onLeave;
	}

}
