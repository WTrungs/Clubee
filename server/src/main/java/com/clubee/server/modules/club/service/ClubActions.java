package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.ClubAction;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ClubActions {

	private static final int TOP_LEVEL = 1;

	private static final Set<ClubAction> NEW_ACTIVITY = EnumSet.of(ClubAction.CREATE_EVENT, ClubAction.PROPOSE_EVENT,
		ClubAction.CREATE_RECRUITMENT);

	private static final Map<ClubAction, Set<String>> GRANTED_BY = grants();

	private ClubActions() {
	}

	static List<String> of(Viewer viewer, TermView currentTerm, boolean hasPreparing, LocalDate today) {
		Set<ClubAction> actions = EnumSet.noneOf(ClubAction.class);
		actions.addAll(viewer.contributed());
		AccessView access = viewer.access();
		GRANTED_BY.forEach((action, codes) -> {
			if (codes.stream().anyMatch(access::canCode)) {
				actions.add(action);
			}
		});
		boolean running = currentTerm != null && currentTerm.status() == TermStatus.RUNNING;
		if (access.canCode("TERM-01") && running && !hasPreparing) {
			actions.add(ClubAction.CREATE_TERM);
		}
		if (access.canCode("ORG-11") && running && !today.isAfter(currentTerm.endOn())) {
			actions.add(ClubAction.ASSIGN_POSITION);
		}
		if (viewer.assignLevel() <= TOP_LEVEL) {
			actions.add(ClubAction.ASSIGN_PRESIDENCY);
		}
		if (viewer.memberStatus() == MemberStatus.ACTIVE) {
			actions.add(ClubAction.REQUEST_PRESIDENCY_TRANSFER);
		}
		if (MemberStatus.WORKING.contains(viewer.memberStatus())) {
			actions.add(ClubAction.PROPOSE_EVENT);
		}
		if (access.roles().contains(PositionRole.JUDGE)) {
			actions.add(ClubAction.VIEW_JUDGING);
		}
		return actions.stream()
			.filter(action -> allowedWhen(viewer.clubStatus(), action))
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

	private static Map<ClubAction, Set<String>> grants() {
		Map<ClubAction, Set<String>> grants = new EnumMap<>(ClubAction.class);
		grants.put(ClubAction.CREATE_EVENT, Set.of("EVT-01"));
		grants.put(ClubAction.MANAGE_MEMBERS, Set.of("MEM-02", "MEM-03", "MEM-05", "MEM-06", "MEM-07", "MEM-08",
			"MEM-09", "MEM-10"));
		grants.put(ClubAction.MANAGE_ORG, Set.of("ORG-01", "ORG-02"));
		grants.put(ClubAction.EDIT_CLUB, Set.of("CLB-01", "CLB-02"));
		grants.put(ClubAction.CHANGE_CLUB_STATUS, Set.of("CLB-03"));
		grants.put(ClubAction.MANAGE_NEWS, Set.of("CLB-04"));
		grants.put(ClubAction.EXPORT_MEMBERS, Set.of("MEM-12"));
		grants.put(ClubAction.MANAGE_RECRUITMENT, Set.of("REC-01"));
		grants.put(ClubAction.CREATE_RECRUITMENT, Set.of("REC-02"));
		grants.put(ClubAction.ASSIGN_RECRUITMENT_JUDGES, Set.of("REC-06"));
		grants.put(ClubAction.MANAGE_ASSETS, Set.of("AST-01", "AST-02", "AST-03", "AST-04", "AST-05"));
		grants.put(ClubAction.MANAGE_CONTRIBUTIONS, Set.of("KPI-03"));
		grants.put(ClubAction.OPEN_DUES, Set.of("FIN-10"));
		grants.put(ClubAction.VIEW_DUES, Set.of("FIN-14"));
		grants.put(ClubAction.VIEW_FINANCE_REPORT, Set.of("FIN-13"));
		grants.put(ClubAction.VIEW_PERMISSIONS, Set.of("ORG-04"));
		grants.put(ClubAction.VIEW_PERSONNEL_HISTORY, Set.of("ORG-03"));
		grants.put(ClubAction.VIEW_SHARED_EVENTS, Set.of("EVT-13"));
		grants.put(ClubAction.VIEW_CLUB_REPORT, Set.of("RPT-01"));
		grants.put(ClubAction.VIEW_AUDIT_LOG, Set.of("RPT-04"));
		grants.put(ClubAction.VIEW_HIDDEN_DOCUMENTS, Set.of("DOC-04"));
		return grants;
	}

	record Viewer(ClubStatus clubStatus, MemberStatus memberStatus, AccessView access, int assignLevel,
		Collection<ClubAction> contributed) {
	}

}
