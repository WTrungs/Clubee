package com.clubee.server.modules.report.service;

import com.clubee.server.modules.club.api.ClubQuery;
import com.clubee.server.modules.member.api.JoinedMembershipView;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.report.dto.ClubHistoryEntryResponse;
import java.text.Collator;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubHistoryService {

	static final String UNKNOWN_CLUB = "CLB";

	private final MembershipQuery membershipQuery;

	private final ClubQuery clubQuery;

	private final DepartmentQuery departments;

	@Transactional(readOnly = true)
	public List<ClubHistoryEntryResponse> history(UUID accountId) {
		Map<UUID, JoinedMembershipView> latest = new LinkedHashMap<>();
		for (JoinedMembershipView membership : membershipQuery.findJoinedByAccount(accountId)) {
			latest.merge(membership.clubId(), membership,
				(current, candidate) -> candidate.joinedOn().isAfter(current.joinedOn()) ? candidate : current);
		}
		Map<UUID, String> names = clubQuery.namesOf(latest.keySet());
		Collator collator = Collator.getInstance(Locale.of("vi"));
		return latest.values().stream()
			.map(membership -> new ClubHistoryEntryResponse(membership.clubId(),
				names.getOrDefault(membership.clubId(), UNKNOWN_CLUB), membership.status(), departmentNameOf(membership),
				membership.joinedOn(), membership.leftOn()))
			.sorted(Comparator.comparing((ClubHistoryEntryResponse row) -> row.status() == MemberStatus.LEFT)
				.thenComparing(ClubHistoryEntryResponse::clubName, collator)
				.thenComparing(ClubHistoryEntryResponse::clubId))
			.toList();
	}

	private String departmentNameOf(JoinedMembershipView membership) {
		if (membership.mainDepartmentId() == null) {
			return null;
		}
		return departments.findAll(membership.clubId()).stream()
			.filter(department -> department.id().equals(membership.mainDepartmentId()))
			.map(ClubDepartment::name)
			.findFirst()
			.orElse(null);
	}

}
