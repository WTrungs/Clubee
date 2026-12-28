package com.clubee.server.modules.roster.service;

import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.roster.dto.DepartmentRefResponse;
import com.clubee.server.modules.roster.dto.MemberContactResponse;
import com.clubee.server.modules.roster.dto.MemberSummaryResponse;
import com.clubee.server.modules.roster.dto.PastMembershipResponse;
import com.clubee.server.modules.roster.dto.PersonRefResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

record MemberContext(
	RosterViewer viewer,
	Map<UUID, AccountProfile> profiles,
	Map<UUID, ClubDepartment> departments,
	Map<UUID, List<StandingPosition>> positions,
	Set<UUID> contactDepartments,
	Set<UUID> studentDepartments) {

	static final String UNKNOWN_PERSON = "Người dùng không còn tồn tại";

	boolean seesContact(MembershipRecord member) {
		return viewer.has(Permission.MEM_04) || inside(contactDepartments, member);
	}

	boolean seesStudentId(MembershipRecord member) {
		return viewer.club().collectsStudentId()
			&& (viewer.has(Permission.MEM_01) || inside(studentDepartments, member));
	}

	String nameOf(UUID accountId) {
		AccountProfile profile = profiles.get(accountId);
		return profile == null ? UNKNOWN_PERSON : profile.fullName();
	}

	PersonRefResponse person(UUID accountId) {
		return new PersonRefResponse(accountId, nameOf(accountId));
	}

	MemberContactResponse contact(MembershipRecord member) {
		AccountProfile profile = profiles.get(member.accountId());
		return profile == null || !seesContact(member) ? null
			: new MemberContactResponse(profile.email(), profile.phone());
	}

	StudentInfo studentInfo(MembershipRecord member) {
		AccountProfile profile = profiles.get(member.accountId());
		return profile == null || !seesStudentId(member) ? null : profile.studentInfo();
	}

	DepartmentRefResponse department(UUID departmentId) {
		ClubDepartment department = departmentId == null ? null : departments.get(departmentId);
		return department == null ? null : new DepartmentRefResponse(department.id(), department.name());
	}

	List<StandingPosition> effectivePositions(MembershipRecord member) {
		return member.status() == MemberStatus.LEFT ? List.of()
			: positions.getOrDefault(member.accountId(), List.of()).stream()
				.filter(StandingPosition::effective)
				.toList();
	}

	MemberSummaryResponse summary(MembershipRecord member) {
		StudentInfo student = studentInfo(member);
		return new MemberSummaryResponse(member.id(), person(member.accountId()), member.status(),
			department(member.mainDepartmentId()),
			effectivePositions(member).stream().map(StandingPosition::title).toList(), member.displayTitle(),
			member.joinedOn(), contact(member), student == null ? null : student.studentId(),
			student == null ? null : student.facultyName(), student == null ? null : student.className(),
			member.version());
	}

	PastMembershipResponse past(MembershipRecord member) {
		DepartmentRefResponse department = department(member.mainDepartmentId());
		return new PastMembershipResponse(member.id(), member.joinedOn(), member.leftOn(), member.exitKind(),
			member.leaveReason(), department == null ? null : department.name());
	}

	private static boolean inside(Set<UUID> departmentIds, MembershipRecord member) {
		return member.mainDepartmentId() != null && departmentIds.contains(member.mainDepartmentId());
	}

}
