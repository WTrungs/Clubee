package com.clubee.server.modules.roster.dto;

import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MemberDetailResponse(
	UUID membershipId,
	PersonRefResponse person,
	MemberStatus status,
	DepartmentRefResponse department,
	List<String> positionTitles,
	String displayTitle,
	LocalDate joinedOn,
	MemberContactResponse contact,
	String studentId,
	String facultyName,
	String className,
	LocalDate leftOn,
	MembershipExit exitKind,
	String leaveReason,
	String internalNote,
	List<MemberInfoChangeResponse> infoHistory,
	List<MemberStatusChangeResponse> history,
	List<PastMembershipResponse> pastMemberships,
	List<DepartmentStintResponse> departmentHistory,
	Integer backlogCount,
	List<String> allowedActions,
	long version) {

	public static MemberDetailResponse of(MemberSummaryResponse summary, BoardView board, List<String> allowedActions) {
		return new MemberDetailResponse(summary.membershipId(), summary.person(), summary.status(),
			summary.department(), summary.positionTitles(), summary.displayTitle(), summary.joinedOn(),
			summary.contact(), summary.studentId(), summary.facultyName(), summary.className(), board.leftOn(),
			board.exitKind(), board.leaveReason(), board.internalNote(), board.infoHistory(), board.history(),
			board.pastMemberships(), board.departmentHistory(), board.backlogCount(), allowedActions,
			summary.version());
	}

	public record BoardView(
		LocalDate leftOn,
		MembershipExit exitKind,
		String leaveReason,
		String internalNote,
		List<MemberInfoChangeResponse> infoHistory,
		List<MemberStatusChangeResponse> history,
		List<PastMembershipResponse> pastMemberships,
		List<DepartmentStintResponse> departmentHistory,
		Integer backlogCount) {

		public static final BoardView HIDDEN = new BoardView(null, null, null, null, null, null, null, null, null);

	}

}
