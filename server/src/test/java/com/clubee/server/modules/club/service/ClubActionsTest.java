package com.clubee.server.modules.club.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.club.api.ScopedClubAction;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.PermissionKey;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClubActionsTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

	private static final AccessView PRESIDENT = new AccessView(Set.of(PositionRole.PRESIDENT), List.of("Chủ nhiệm"),
		Set.of(PermissionKey.values()), java.util.stream.Stream.concat(
			java.util.Arrays.stream(PermissionKey.values()).flatMap(permission -> permission.codes().stream()),
			java.util.stream.Stream.of("ORG-04", "EVT-13", "FIN-14", "FIN-13", "RPT-01", "RPT-04", "DOC-04", "CLB-03", "CLB-04", "CLB-05", "CLB-06", "CLB-07", "ORG-03", "MEM-12", "KPI-03"))
			.collect(java.util.stream.Collectors.toSet()));

	@Test
	void presidentOfActiveClubGetsEveryAction() {
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, PRESIDENT, term(TermStatus.RUNNING, TODAY)))
			.containsExactlyInAnyOrder("CREATE_EVENT", "CREATE_TERM", "MANAGE_MEMBERS", "MANAGE_ORG", "EDIT_CLUB", "ASSIGN_POSITION",
				"ASSIGN_PRESIDENCY", "PROPOSE_EVENT", "VIEW_PERMISSIONS", "VIEW_SHARED_EVENTS", "VIEW_DUES",
				"VIEW_FINANCE_REPORT", "VIEW_CLUB_REPORT", "VIEW_AUDIT_LOG", "VIEW_HIDDEN_DOCUMENTS",
				"CHANGE_CLUB_STATUS", "MANAGE_NEWS", "REQUEST_PRESIDENCY_TRANSFER", "MANAGE_ASSETS",
				"VIEW_PERSONNEL_HISTORY", "EXPORT_MEMBERS", "MANAGE_CONTRIBUTIONS");
	}

	@Test
	void openingDuesNeedsItsOwnPermission() {
		AccessView treasurer = new AccessView(Set.of(PositionRole.TREASURER), List.of("Thủ quỹ"), Set.of(),
			Set.of("FIN-10"));
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, treasurer, null)).contains("OPEN_DUES");
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, PRESIDENT, null)).doesNotContain("OPEN_DUES");
	}

	@Test
	void scopedActionsAreReturnedAndDissolvedClubKeepsOnlyTheViewOnes() {
		List<ScopedClubAction> scoped = List.of(ScopedClubAction.values());
		assertThat(ClubActions.of(ClubStatus.ACTIVE, MemberStatus.ACTIVE, AccessView.NONE, null, TODAY, false, scoped))
			.contains(scoped.stream().map(ScopedClubAction::name).toArray(String[]::new));
		assertThat(ClubActions.of(ClubStatus.DISSOLVED, MemberStatus.ACTIVE, AccessView.NONE, null, TODAY, false, scoped))
			.contains("VIEW_WORKLOAD", "VIEW_TIMELINE")
			.doesNotContain("ASSIGN_TASK", "SEND_ANNOUNCEMENT");
	}

	@Test
	void suspendedClubBlocksNewActivities() {
		assertThat(actions(ClubStatus.SUSPENDED, MemberStatus.ACTIVE, PRESIDENT, term(TermStatus.RUNNING, TODAY)))
			.contains("EDIT_CLUB", "CHANGE_CLUB_STATUS", "MANAGE_NEWS")
			.doesNotContain("CREATE_EVENT", "PROPOSE_EVENT");
	}

	@Test
	void dissolvedClubKeepsOnlyViewActions() {
		assertThat(actions(ClubStatus.DISSOLVED, MemberStatus.ACTIVE, PRESIDENT, term(TermStatus.RUNNING, TODAY)))
			.isNotEmpty()
			.allMatch(action -> action.startsWith("VIEW_"));
	}

	@Test
	void overdueOrHandingOverTermBlocksAssigningPositions() {
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, PRESIDENT,
			term(TermStatus.RUNNING, TODAY.minusDays(1)))).doesNotContain("ASSIGN_POSITION");
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, PRESIDENT, term(TermStatus.HANDING_OVER, TODAY)))
			.doesNotContain("ASSIGN_POSITION");
	}

	@Test
	void plainMemberOnlyProposesEventsAndOnLeaveMemberGetsNothing() {
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ACTIVE, AccessView.NONE, null))
			.contains("REQUEST_PRESIDENCY_TRANSFER");
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.PROBATION, AccessView.NONE, null))
			.containsExactly("PROPOSE_EVENT");
		assertThat(actions(ClubStatus.ACTIVE, MemberStatus.ON_LEAVE, AccessView.NONE, null)).isEmpty();
	}

	@Test
	void createTermDependsOnSmallPermissionRunningStateAndAbsenceOfPreparingTerm() {
		AccessView custom = new AccessView(Set.of(PositionRole.CUSTOM), List.of("Điều phối nhiệm kỳ"), Set.of(), Set.of("TERM-01"));
		assertThat(ClubActions.of(ClubStatus.ACTIVE, MemberStatus.ACTIVE, custom, term(TermStatus.RUNNING, TODAY), TODAY, false))
			.contains("CREATE_TERM");
		assertThat(ClubActions.of(ClubStatus.ACTIVE, MemberStatus.ACTIVE, custom, term(TermStatus.RUNNING, TODAY), TODAY, true))
			.doesNotContain("CREATE_TERM");
		assertThat(ClubActions.of(ClubStatus.ACTIVE, MemberStatus.ACTIVE, custom, term(TermStatus.HANDING_OVER, TODAY), TODAY, false))
			.doesNotContain("CREATE_TERM");
		assertThat(ClubActions.of(ClubStatus.ACTIVE, MemberStatus.ACTIVE, custom, null, TODAY, false))
			.doesNotContain("CREATE_TERM");
	}

	private static List<String> actions(ClubStatus clubStatus, MemberStatus memberStatus, AccessView access,
		TermView term) {
		return ClubActions.of(clubStatus, memberStatus, access, term, TODAY);
	}

	private static TermView term(TermStatus status, LocalDate endOn) {
		return new TermView(UUID.randomUUID(), UUID.randomUUID(), "Nhiệm kỳ", endOn.minusYears(1), endOn, status);
	}

}
