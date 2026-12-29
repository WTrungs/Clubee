package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

final class ClubActions {

	private static final Set<ClubAction> NEW_ACTIVITY = EnumSet.of(ClubAction.CREATE_EVENT, ClubAction.PROPOSE_EVENT, ClubAction.CREATE_RECRUITMENT);

	private static final java.util.Map<ClubAction, String> BOARD_ACTIONS = java.util.Map.of(
		ClubAction.VIEW_PERMISSIONS, "ORG-04", ClubAction.VIEW_SHARED_EVENTS, "EVT-13",
		ClubAction.VIEW_DUES, "FIN-14", ClubAction.VIEW_FINANCE_REPORT, "FIN-13",
		ClubAction.VIEW_CLUB_REPORT, "RPT-01", ClubAction.VIEW_AUDIT_LOG, "RPT-04",
		ClubAction.VIEW_HIDDEN_DOCUMENTS, "DOC-04", ClubAction.CHANGE_CLUB_STATUS, "CLB-03");

	private ClubActions() {
	}

	static List<String> of(ClubStatus clubStatus, MemberStatus memberStatus, AccessView access, TermView currentTerm,
		LocalDate today) {
		return of(clubStatus, memberStatus, access, currentTerm, today, false);
	}

	static List<String> of(ClubStatus clubStatus, MemberStatus memberStatus, AccessView access, TermView currentTerm,
		LocalDate today, boolean hasPreparing) {
		Set<ClubAction> actions = EnumSet.noneOf(ClubAction.class);
		if (access.canCode("TERM-01") && currentTerm != null && currentTerm.status() == TermStatus.RUNNING
			&& !hasPreparing) {
			actions.add(ClubAction.CREATE_TERM);
		}
		if (memberStatus == MemberStatus.ACTIVE) actions.add(ClubAction.REQUEST_PRESIDENCY_TRANSFER);
		if (access.can(PermissionKey.CREATE_EVENT)) {
			actions.add(ClubAction.CREATE_EVENT);
		}
		if (access.can(PermissionKey.MANAGE_MEMBERS)) {
			actions.add(ClubAction.MANAGE_MEMBERS);
		}
		if (access.can(PermissionKey.MANAGE_DEPARTMENTS)) {
			actions.add(ClubAction.MANAGE_ORG);
		}
		if (access.can(PermissionKey.CONFIGURE_CLUB)) {
			actions.add(ClubAction.EDIT_CLUB);
		}
		boolean assigns = access.can(PermissionKey.ASSIGN_POSITIONS);
		if (assigns && currentTerm != null && currentTerm.status() == TermStatus.RUNNING
			&& !today.isAfter(currentTerm.endOn())) {
			actions.add(ClubAction.ASSIGN_POSITION);
		}
		if (assigns && access.isPresidency()) {
			actions.add(ClubAction.ASSIGN_PRESIDENCY);
		}
		if (memberStatus == MemberStatus.ACTIVE || memberStatus == MemberStatus.PROBATION) {
			actions.add(ClubAction.PROPOSE_EVENT);
		}
        if (access.canCode("REC-01")) actions.add(ClubAction.MANAGE_RECRUITMENT);
        if (access.canCode("REC-02")) actions.add(ClubAction.CREATE_RECRUITMENT);
        if (access.canCode("REC-06")) actions.add(ClubAction.ASSIGN_RECRUITMENT_JUDGES);
        if (access.roles().contains(com.clubee.server.modules.org.api.PositionRole.JUDGE)) actions.add(ClubAction.VIEW_JUDGING);
		BOARD_ACTIONS.forEach((action, code) -> { if (access.canCode(code)) actions.add(action); });
		if (access.canCode("CLB-04") || access.canCode("CLB-05") || access.canCode("CLB-06") || access.canCode("CLB-07")) actions.add(ClubAction.MANAGE_NEWS);
		return actions.stream()
			.filter(action -> allowedWhen(clubStatus, action))
			.map(ClubAction::name)
			.toList();
	}

	private static boolean allowedWhen(ClubStatus clubStatus, ClubAction action) {
		return switch (clubStatus) {
			case ACTIVE -> true;
			case SUSPENDED -> !NEW_ACTIVITY.contains(action);
			case DISSOLVED -> action.name().startsWith("VIEW_");
		};
	}

}
