package com.clubee.server.modules.roster.service;

import com.clubee.server.common.text.SearchText;
import com.clubee.server.modules.account.api.AccountProfile;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.api.StandingPosition;
import com.clubee.server.modules.roster.dto.MemberFilter;
import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MemberSearch {

	static final String NO_ROLE = "NONE";

	static final Set<PositionRole> ROLE_FILTERS = Set.of(PositionRole.PRESIDENT, PositionRole.VICE_PRESIDENT,
		PositionRole.TREASURER, PositionRole.DEPARTMENT_HEAD, PositionRole.DEPARTMENT_VICE_HEAD);

	private final MembershipRecords records;

	private final MemberContexts contexts;

	record Result(MemberContext context, List<MembershipRecord> members) {
	}

	Result find(RosterViewer viewer, MemberFilter filter) {
		List<MembershipRecord> members = records.findByClub(viewer.clubId(), statusesOf(filter)).stream()
			.filter(MembershipRecord::hasJoined)
			.toList();
		MemberContext context = contexts.load(viewer,
			members.stream().map(MembershipRecord::accountId).collect(Collectors.toSet()));
		return new Result(context, members.stream()
			.filter(matching(filter, context))
			.sorted(byName(context))
			.toList());
	}

	static Set<MemberStatus> statusesOf(MemberFilter filter) {
		Set<MemberStatus> requested = Arrays.stream(MemberStatus.values())
			.filter(status -> status != MemberStatus.PENDING && filter.statuses().contains(status.name()))
			.collect(Collectors.toSet());
		return requested.isEmpty() ? MemberStatus.ROSTER : requested;
	}

	static boolean filtersByRole(String role) {
		return NO_ROLE.equals(role) || ROLE_FILTERS.stream().anyMatch(candidate -> candidate.name().equals(role));
	}

	static Comparator<MembershipRecord> byName(MemberContext context) {
		return Comparator
			.comparing((MembershipRecord member) -> context.nameOf(member.accountId()),
				Collator.getInstance(Locale.of("vi")))
			.thenComparing(MembershipRecord::id);
	}

	private static Predicate<MembershipRecord> matching(MemberFilter filter, MemberContext context) {
		String keyword = SearchText.normalize(filter.keyword());
		return member -> (blank(filter.departmentId())
			|| member.mainDepartmentId() != null && member.mainDepartmentId().toString().equals(filter.departmentId()))
			&& (blank(filter.joinYear())
				|| String.valueOf(member.joinedOn().getYear()).equals(filter.joinYear().strip()))
			&& matchesRole(filter.role(), context.effectivePositions(member))
			&& (keyword.isEmpty() || SearchText.normalize(searchable(member, context)).contains(keyword));
	}

	private static boolean matchesRole(String role, List<StandingPosition> held) {
		if (!filtersByRole(role)) {
			return true;
		}
		return NO_ROLE.equals(role) ? held.isEmpty()
			: held.stream().anyMatch(position -> position.role().name().equals(role));
	}

	private static String searchable(MembershipRecord member, MemberContext context) {
		AccountProfile profile = context.profiles().get(member.accountId());
		StudentInfo student = context.studentInfo(member);
		return Stream.of(context.nameOf(member.accountId()), member.displayTitle(),
				profile == null || !context.seesContact(member) ? null : profile.email(),
				student == null ? null : student.studentId())
			.filter(Objects::nonNull)
			.collect(Collectors.joining(" "));
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

}
