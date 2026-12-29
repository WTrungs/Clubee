package com.clubee.server.modules.roster.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.club.api.ClubMembershipPolicy;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.roster.dto.MemberFilter;
import com.clubee.server.modules.roster.dto.MemberSummaryResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MemberContextTest {

	private static final UUID CLUB = UUID.randomUUID();

	private static final UUID VIEWER = UUID.randomUUID();

	private static final UUID PERSON = UUID.randomUUID();

	private static final UUID MEDIA = UUID.randomUUID();

	private static final UUID LOGISTICS = UUID.randomUUID();

	private static final LocalDate DAY = LocalDate.of(2026, 5, 1);

	@Test
	void clubPermissionsReachEveryDepartment() {
		MemberContext context = context(true, Set.of(Permission.MEM_01, Permission.MEM_04), Set.of(), Set.of());

		MemberSummaryResponse summary = context.summary(member(LOGISTICS, MemberStatus.ACTIVE));

		assertThat(summary.contact().email()).isEqualTo("an@example.test");
		assertThat(summary.studentId()).isEqualTo("23520001");
	}

	@Test
	void departmentPermissionsStopAtTheirDepartment() {
		MemberContext context = context(true, Set.of(), Set.of(MEDIA), Set.of(MEDIA));

		assertThat(context.summary(member(MEDIA, MemberStatus.ACTIVE)).contact()).isNotNull();
		assertThat(context.summary(member(LOGISTICS, MemberStatus.ACTIVE)).contact()).isNull();
		assertThat(context.summary(member(LOGISTICS, MemberStatus.ACTIVE)).studentId()).isNull();
		assertThat(context.summary(member(null, MemberStatus.ACTIVE)).contact()).isNull();
	}

	@Test
	void studentIdsStayHiddenWhenTheClubDoesNotCollectThem() {
		MemberContext context = context(false, Set.of(Permission.MEM_01, Permission.MEM_04), Set.of(), Set.of());

		MemberSummaryResponse summary = context.summary(member(MEDIA, MemberStatus.ACTIVE));

		assertThat(summary.contact()).isNotNull();
		assertThat(summary.studentId()).isNull();
		assertThat(summary.className()).isNull();
	}

	@Test
	void formerMembersKeepNoPositionTitles() {
		MemberContext context = context(false, Set.of(), Set.of(), Set.of());

		assertThat(context.summary(member(MEDIA, MemberStatus.ACTIVE)).positionTitles())
			.containsExactly("Trưởng ban Truyền thông");
		assertThat(context.summary(member(MEDIA, MemberStatus.LEFT)).positionTitles()).isEmpty();
	}

	@Test
	void exportFilterIsDescribedInPlainWords() {
		MemberContext context = context(false, Set.of(), Set.of(), Set.of());

		assertThat(MemberExportService.filterText(new MemberFilter(null, null, null, null, null), context))
			.isEqualTo("Không lọc");
		assertThat(MemberExportService.filterText(new MemberFilter(" an ", List.of("ACTIVE", "SAI"), MEDIA.toString(),
			"DEPARTMENT_HEAD", "2026"), context))
			.isEqualTo("Chính thức, ban Truyền thông, chức vụ Trưởng ban, vào năm 2026, từ khóa \"an\"");
		assertThat(MemberExportService.filterText(new MemberFilter(null, null, null, "NONE", null), context))
			.isEqualTo("không giữ chức vụ");
	}

	@Test
	void unknownStatusFiltersFallBackToTheRoster() {
		assertThat(MemberSearch.statusesOf(new MemberFilter(null, List.of("PENDING", "SAI"), null, null, null)))
			.isEqualTo(MemberStatus.ROSTER);
		assertThat(MemberSearch.statusesOf(new MemberFilter(null, List.of("LEFT"), null, null, null)))
			.containsExactly(MemberStatus.LEFT);
	}

	private static MemberContext context(boolean collectsStudentId, Set<Permission> permissions,
		Set<UUID> contactDepartments, Set<UUID> studentDepartments) {
		RosterViewer viewer = new RosterViewer(new ClubMembershipPolicy(CLUB, "CLB Thử", "CT", DAY, false,
			collectsStudentId, true, 7), VIEWER, permissions);
		return new MemberContext(viewer,
			Map.of(PERSON, new AccountProfile(PERSON, "Nguyễn Văn An", "an@example.test", null,
				new StudentInfo("23520001", "f-se", "Công nghệ phần mềm", "KTPM2023.1"))),
			Map.of(MEDIA, new ClubDepartment(MEDIA, "Truyền thông", false), LOGISTICS,
				new ClubDepartment(LOGISTICS, "Hậu cần", false)),
			Map.of(PERSON, List.of(
				new StandingPosition(UUID.randomUUID(), PERSON, PositionRole.DEPARTMENT_HEAD, "Trưởng ban Truyền thông",
					MEDIA, DAY, true),
				new StandingPosition(UUID.randomUUID(), PERSON, PositionRole.TREASURER, "Thủ quỹ", null,
					DAY.plusYears(1), false))),
			contactDepartments, studentDepartments);
	}

	private static MembershipRecord member(UUID department, MemberStatus status) {
		return new MembershipRecord(UUID.randomUUID(), CLUB, PERSON, status, DAY, null, department, null, Instant.EPOCH,
			null, null, null, null, null, 0);
	}

}
