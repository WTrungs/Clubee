package com.clubee.server.modules.club.service;

import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.ClubMembershipSummaryProvider;
import com.clubee.server.modules.club.dto.ClubImageUrls;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.org.api.DepartmentView;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ClubMembershipSummaryService implements ClubMembershipSummaryProvider {

	private final ClubRepository clubRepository;

	private final MembershipQuery membershipQuery;

	private final ClubAccess clubAccess;

	private final DepartmentQuery departmentQuery;

	@Override
	@Transactional(readOnly = true)
	public List<ClubMembershipSummary> membershipsOf(UUID accountId) {
		List<MembershipView> memberships = membershipQuery.findCurrentByAccount(accountId);
		if (memberships.isEmpty()) {
			return List.of();
		}
		Map<UUID, Club> clubs = clubRepository
			.findByIdIn(memberships.stream().map(MembershipView::clubId).toList())
			.stream()
			.collect(Collectors.toMap(Club::getId, Function.identity()));
		Collator collator = Collator.getInstance(Locale.of("vi"));
		return memberships.stream()
			.filter(membership -> clubs.containsKey(membership.clubId()))
			.map(membership -> summary(clubs.get(membership.clubId()), membership))
			.sorted(Comparator.comparing(ClubMembershipSummary::clubName, collator::compare))
			.toList();
	}

	private ClubMembershipSummary summary(Club club, MembershipView membership) {
		return new ClubMembershipSummary(
			club.getId(),
			club.getName(),
			club.getShortName(),
			ClubImageUrls.logo(club, membership.canAccessClub()),
			ClubImageUrls.cover(club, membership.canAccessClub()),
			club.getField(),
			membership.status().name(),
			departmentName(membership),
			clubAccess.accessOf(club.getId(), membership.accountId()).positionTitles(),
			membershipQuery.countRoster(club.getId()),
			club.getStatus().name());
	}

	private String departmentName(MembershipView membership) {
		if (membership.mainDepartmentId() == null) {
			return null;
		}
		return departmentQuery.find(membership.clubId(), membership.mainDepartmentId())
			.map(DepartmentView::name)
			.orElse(null);
	}

}
