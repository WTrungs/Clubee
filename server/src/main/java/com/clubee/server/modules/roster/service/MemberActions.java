package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.HandoverAppointees;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberActions {

	static final String ASSIGN_POSITION = "ASSIGN_POSITION";

	static final String EDIT_INFO = "EDIT_INFO";

	static final String TRANSFER_DEPARTMENT = "TRANSFER_DEPARTMENT";

	private final MemberRanks ranks;

	private final StandingPositions positions;

	private final HandoverAppointees appointees;

	List<String> ofMember(RosterViewer viewer, MembershipRecord member) {
		boolean edits = member.status() != MemberStatus.LEFT && viewer.has(Permission.MEM_06);
		List<MemberTransition> candidates = candidates(viewer, member);
		OptionalInt level = candidates.isEmpty() && !edits ? OptionalInt.empty()
			: ranks.levelOf(viewer, member.accountId());
		List<String> actions = new ArrayList<>(candidates.stream()
			.filter(action -> ranks.outranks(viewer, action.permission(), level))
			.map(MemberTransition::name)
			.toList());
		if (member.status() == MemberStatus.ACTIVE && viewer.has(Permission.ORG_11)
			&& positions.assignable(viewer.clubId())) {
			actions.add(ASSIGN_POSITION);
		}
		if (edits && (viewer.is(member.accountId()) || ranks.outranks(viewer, Permission.MEM_06, level))) {
			actions.add(EDIT_INFO);
		}
		if (member.status().onRoster() && viewer.has(Permission.MEM_10)) {
			actions.add(TRANSFER_DEPARTMENT);
		}
		return List.copyOf(actions);
	}

	List<String> ofRequest(RosterViewer viewer, MembershipRecord request) {
		return candidates(viewer, request).stream().map(MemberTransition::name).toList();
	}

	private List<MemberTransition> candidates(RosterViewer viewer, MembershipRecord member) {
		if (viewer.is(member.accountId())) {
			return List.of();
		}
		return Arrays.stream(MemberTransition.values())
			.filter(action -> viewer.has(action.permission()) && action.startsFrom(member.status()))
			.filter(action -> action != MemberTransition.APPROVE_PROBATION || viewer.club().probationStep())
			.filter(action -> action != MemberTransition.PUT_ON_LEAVE
				|| !appointees.includes(viewer.clubId(), member.accountId()))
			.toList();
	}

}
