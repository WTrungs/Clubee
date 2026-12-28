package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.text.QueryParams;
import com.clubee.server.modules.event.api.MemberEventDuties;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MembershipChange;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipLedger;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.roster.dto.MemberDetailResponse;
import com.clubee.server.modules.roster.dto.MemberTransitionRequest;
import com.clubee.server.modules.roster.entity.LeaveRequestStatus;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberTransitionService {

	private final RosterGate gate;

	private final MemberRanks ranks;

	private final MembershipRecords records;

	private final MembershipLedger ledger;

	private final MemberDepartures departures;

	private final LeaveRules leaveRules;

	private final LeaveRequests leaveRequests;

	private final MemberEventDuties duties;

	private final DepartmentQuery departments;

	private final RosterPeople people;

	private final MemberNotices notices;

	private final MemberAudit audit;

	private final MemberDetailService details;

	private final Clock clock;

	@Transactional
	public MemberDetailResponse transition(String clubId, UUID actorId, String membershipId,
		MemberTransitionRequest request) {
		Optional<MemberTransition> requested = MemberTransition.parse(request.action());
		Set<UUID> hosts = requested.filter(action -> action == MemberTransition.REMOVE)
			.flatMap(action -> hostClubsOf(clubId, membershipId))
			.orElse(Set.of());
		RosterViewer viewer = gate.enterForWrite(clubId, actorId, hosts);
		if (!viewer.has(Permission.MEM_03) && !viewer.has(Permission.MEM_07) && !viewer.has(Permission.MEM_08)) {
			throw new BusinessException(ErrorCode.FORBIDDEN).withDetail("error.member.forbidden.transition");
		}
		MembershipRecord member = QueryParams.uuid(membershipId)
			.flatMap(id -> records.find(viewer.clubId(), id))
			.orElseThrow(RosterGate::memberNotFound);
		MemberTransition action = requested.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION)
			.withDetail("error.member.validation.action"));
		RosterGate.requireVersion(request.version(), member.version(), "error.member.versionConflict");
		requireAllowed(viewer, member, action);
		MembershipChange change = MemberDepartures.change(actorId, reasonOf(action, request.reason()), clock);
		String fullName = people.of(member.accountId()).fullName();
		MembershipRecord changed = switch (action) {
			case APPROVE_PROBATION, APPROVE_ACTIVE -> approve(viewer, member, action, request.departmentId(), change);
			case REJECT -> reject(viewer, member, change);
			case CONFIRM, RETURN -> move(member, action, change);
			case PUT_ON_LEAVE -> putOnLeave(member, fullName, change);
			case REMOVE -> remove(viewer, member, fullName, hosts, change);
		};
		return details.detail(viewer, changed);
	}

	private void requireAllowed(RosterViewer viewer, MembershipRecord member, MemberTransition action) {
		if (viewer.is(member.accountId())) {
			throw new BusinessException(ErrorCode.SELF_TRANSITION);
		}
		RosterGate.require(viewer, action.permission(), action.answersRequest() ? "error.member.forbidden.approve"
			: action == MemberTransition.REMOVE ? "error.member.forbidden.remove" : "error.member.forbidden.status");
		if (!action.answersRequest()) {
			ranks.requireOutranks(viewer, action.permission(), member.accountId(),
				action == MemberTransition.REMOVE ? "error.member.level.remove" : "error.member.level.status");
		}
		if (!action.startsFrom(member.status())) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.member.transition.status", member.status().label());
		}
		if (action == MemberTransition.APPROVE_PROBATION && !viewer.club().probationStep()) {
			throw new BusinessException(ErrorCode.INVALID_TRANSITION)
				.withDetail("error.member.transition.noProbation");
		}
	}

	private MembershipRecord approve(RosterViewer viewer, MembershipRecord member, MemberTransition action,
		String departmentId, MembershipChange change) {
		DepartmentView department = departments.findActive(viewer.clubId()).stream()
			.filter(candidate -> candidate.id().toString().equals(departmentId))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.member.validation.department")
				.withFieldError("departmentId", "validation.member.department"));
		MembershipRecord approved = ledger.approve(member.id(), action.to(),
			new MainDepartment(department.id(), department.name()), change);
		audit.statusChanged(approved, change.actorId(), member.status(), change.reason());
		notices.requestApproved(viewer.club(), member.accountId(), change.actorId());
		return approved;
	}

	private MembershipRecord reject(RosterViewer viewer, MembershipRecord member, MembershipChange change) {
		MembershipRecord rejected = ledger.leave(member.id(), MembershipExit.REJECTED, change);
		audit.statusChanged(rejected, change.actorId(), member.status(), change.reason());
		notices.requestRejected(viewer.club(), member.accountId(), change.reason(), change.actorId());
		return rejected;
	}

	private MembershipRecord move(MembershipRecord member, MemberTransition action, MembershipChange change) {
		MembershipRecord moved = ledger.changeStatus(member.id(), action.to(), change);
		audit.statusChanged(moved, change.actorId(), member.status(), change.reason());
		return moved;
	}

	private MembershipRecord putOnLeave(MembershipRecord member, String fullName, MembershipChange change) {
		leaveRules.requireFree(member, fullName);
		MembershipRecord moved = move(member, MemberTransition.PUT_ON_LEAVE, change);
		leaveRequests.closePending(member.id(), LeaveRequestStatus.APPROVED, change.actorId(), change.reason());
		return moved;
	}

	private MembershipRecord remove(RosterViewer viewer, MembershipRecord member, String fullName, Set<UUID> hosts,
		MembershipChange change) {
		departures.requireLocked(member, hosts, "error.member.versionConflict");
		MembershipRecord removed = departures.remove(member, fullName, change);
		notices.removed(viewer.club(), member.accountId(), change.reason(), change.actorId());
		return removed;
	}

	private Optional<Set<UUID>> hostClubsOf(String clubId, String membershipId) {
		return QueryParams.uuid(clubId).flatMap(club -> QueryParams.uuid(membershipId)
			.flatMap(id -> records.accountOf(club, id))
			.map(accountId -> duties.hostClubsOf(club, accountId)));
	}

	private static String reasonOf(MemberTransition action, String value) {
		return action.approves() ? Reasons.optional(value, "reason", "error.member.validation.reasonLength")
			: Reasons.require(value, "reason", "error.member.validation.reason");
	}

}
