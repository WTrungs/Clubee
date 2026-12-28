package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrorDetail;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.roster.dto.CreateLeaveRequest;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import com.clubee.server.modules.roster.dto.MyMembershipResponse;
import com.clubee.server.modules.roster.dto.MyMembershipTransitionRequest;
import com.clubee.server.modules.roster.dto.ResignBlockerResponse;
import com.clubee.server.modules.roster.dto.VersionRequest;
import com.clubee.server.modules.roster.entity.LeaveRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import com.clubee.server.modules.roster.repository.LeaveRequestRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MyMembershipService {

	private static final String RETURN = "RETURN";

	private static final String RESIGN = "RESIGN";

	private final RosterGate gate;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final LeaveRequestRepository requests;

	private final LeaveRequests leaveRequests;

	private final LeaveRules leaveRules;

	private final ResignBlockers resignBlockers;

	private final MemberDepartures departures;

	private final MemberEventDuties duties;

	private final DepartmentQuery departments;

	private final RosterPeople people;

	private final MemberNotices notices;

	private final MemberAudit audit;

	private final Clock clock;

	@Transactional(readOnly = true)
	public MyMembershipResponse find(String clubId, UUID accountId) {
		return response(ownMembership(gate.enter(clubId, accountId)));
	}

	@Transactional
	public MyMembershipResponse requestLeave(String clubId, UUID accountId, CreateLeaveRequest request) {
		RosterViewer viewer = gate.enterForWrite(clubId, accountId);
		MembershipRecord member = ownMembership(viewer);
		if (leaveRequests.latestOf(member.id()).filter(LeaveRequest::isPending).isPresent()) {
			throw new BusinessException(ErrorCode.LEAVE_REQUEST_EXISTS);
		}
		if (member.status() != MemberStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.leave.onlyActive");
		}
		List<String> blockers = leaveRules.blockersOf(member);
		if (!blockers.isEmpty()) {
			throw new BusinessException(ErrorCode.HOLDS_STANDING_POSITION)
				.withDetail("error.leave.blocked", String.join(" ", blockers));
		}
		String reason = Reasons.require(request.reason(), "reason", "error.leave.validation.reason");
		requests.saveAndFlush(LeaveRequest.of(viewer.clubId(), member.id(), accountId, reason));
		notices.leaveRequested(viewer.club(), people.of(accountId).fullName(), reason, accountId);
		return response(member);
	}

	@Transactional
	public MyMembershipResponse withdrawLeave(String clubId, UUID accountId, String requestId, VersionRequest request) {
		MembershipRecord member = ownMembership(gate.enterForWrite(clubId, accountId));
		LeaveRequest leave = QueryParams.uuid(requestId)
			.flatMap(id -> requests.findByIdAndClubId(id, member.clubId()))
			.filter(found -> found.getMembershipId().equals(member.id()))
			.orElseThrow(() -> new BusinessException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
		RosterGate.requireVersion(request.version(), leave.getVersion(), "error.leave.versionConflict.mine");
		if (!leave.isPending()) {
			throw new BusinessException(ErrorCode.REQUEST_CLOSED).withDetail("error.leave.closed.mine");
		}
		leave.close(LeaveRequestStatus.WITHDRAWN, accountId, Instant.now(clock), null);
		requests.saveAndFlush(leave);
		return response(member);
	}

	@Transactional
	public MyMembershipResponse transition(String clubId, UUID accountId, MyMembershipTransitionRequest request) {
		boolean resigning = RESIGN.equals(request.action());
		Set<UUID> hosts = resigning ? QueryParams.uuid(clubId).map(id -> duties.hostClubsOf(id, accountId))
			.orElse(Set.of()) : Set.of();
		RosterViewer viewer = gate.enterForWrite(clubId, accountId, hosts);
		MembershipRecord member = ownMembership(viewer);
		if (!resigning && !RETURN.equals(request.action())) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail("error.member.validation.action");
		}
		RosterGate.requireVersion(request.version(), member.version(), "error.member.versionConflict.mine");
		return resigning ? resign(viewer, member, hosts, request.reason()) : comeBack(viewer, member);
	}

	private MyMembershipResponse comeBack(RosterViewer viewer, MembershipRecord member) {
		if (member.status() != MemberStatus.ON_LEAVE) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION).withDetail("error.leave.onlyOnLeave");
		}
		MembershipRecord back = ledger.changeStatus(member.id(), MemberStatus.ACTIVE,
			MemberDepartures.change(viewer.accountId(), null, clock));
		audit.statusChanged(back, viewer.accountId(), member.status(), null);
		notices.returned(viewer.club(), people.of(viewer.accountId()).fullName(), viewer.accountId());
		return response(back);
	}

	private MyMembershipResponse resign(RosterViewer viewer, MembershipRecord member, Set<UUID> hosts, String value) {
		departures.requireLocked(member, hosts, "error.member.versionConflict.mine");
		List<ResignBlockerResponse> blockers = resignBlockers.of(member);
		if (!blockers.isEmpty()) {
			throw new BusinessException(ErrorCode.RESIGN_BLOCKED).withErrors(blockers.stream()
				.map(blocker -> new FieldErrorDetail("blockers", blocker.title()))
				.toList());
		}
		String reason = Reasons.require(value, "reason", "error.leave.validation.resign");
		Collection<UUID> managers = notices.managersOf(viewer.clubId());
		MembershipChange change = MemberDepartures.change(viewer.accountId(), reason, clock);
		MembershipRecord left = departures.resign(member, change);
		notices.resigned(viewer.club(), managers, people.of(viewer.accountId()).fullName(), reason,
			viewer.accountId());
		return response(left);
	}

	private MembershipRecord ownMembership(RosterViewer viewer) {
		return records.findByPerson(viewer.clubId(), viewer.accountId()).stream()
			.filter(member -> member.status().onRoster())
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
	}

	private MyMembershipResponse response(MembershipRecord member) {
		Optional<LeaveRequest> latest = leaveRequests.latestOf(member.id());
		boolean pending = latest.filter(LeaveRequest::isPending).isPresent();
		boolean onRoster = member.status().onRoster();
		List<String> actions = new ArrayList<>();
		if (member.status() == MemberStatus.ACTIVE && !pending) {
			actions.add("REQUEST_LEAVE");
		}
		if (pending) {
			actions.add("WITHDRAW_LEAVE_REQUEST");
		}
		if (member.status() == MemberStatus.ON_LEAVE) {
			actions.add(RETURN);
		}
		if (onRoster) {
			actions.add(RESIGN);
		}
		return new MyMembershipResponse(member.id(), member.status(), departmentOf(member), member.joinedOn(),
			latest.map(request -> leaveRequests.toResponse(request, member, member.accountId(), false)).orElse(null),
			member.status() == MemberStatus.ACTIVE ? leaveRules.blockersOf(member) : List.of(),
			onRoster ? resignBlockers.of(member) : List.of(), List.copyOf(actions), member.version());
	}

	private DepartmentRefResponse departmentOf(MembershipRecord member) {
		return departments.findAll(member.clubId()).stream()
			.filter(department -> department.id().equals(member.mainDepartmentId()))
			.findFirst()
			.map((ClubDepartment department) -> new DepartmentRefResponse(department.id(), department.name()))
			.orElse(null);
	}

}
