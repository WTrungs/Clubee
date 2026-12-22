package com.clubee.server.modules.club.service;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.OpenRecruitment;
import com.clubee.server.modules.club.dto.ClubDirectoryEntryResponse;
import com.clubee.server.modules.club.dto.MyClubMembershipResponse;
import com.clubee.server.modules.club.dto.PublicClubCardResponse;
import com.clubee.server.modules.club.dto.PublicClubProfileResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.SearchText;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.text.Collator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClubDirectoryService {

	private static final int MAX_PAGE = 100_000;

	private static final int MAX_SIZE = 200;

	private static final String REQUEST_TO_JOIN = "REQUEST_TO_JOIN";

	private final ClubRepository clubRepository;

	private final MembershipQuery membershipQuery;

	private final ClubGuard clubGuard;

	private final PublicNewsService publicNews;

	private final OpenActivityFeed openActivities;

	private final ClubEventQuery clubEvents;

	@Transactional(readOnly = true)
	public PageResponse<ClubDirectoryEntryResponse> directory(UUID accountId, String keyword, int page, int size) {
		Map<UUID, MembershipView> memberships = membershipQuery.findCurrentByAccount(accountId).stream()
			.collect(Collectors.toMap(MembershipView::clubId, Function.identity()));
		return PageResponse.from(clubRepository
			.searchDirectory(ClubStatus.DISSOLVED, memberships.keySet(), SearchText.normalize(keyword),
				pageOf(page, size))
			.map(club -> entry(club, memberships.get(club.getId()))));
	}

	@Transactional(readOnly = true)
	public PageResponse<PublicClubCardResponse> publicClubs(String keyword, String field, int page, int size) {
		Page<Club> clubs = clubRepository.searchByStatus(ClubStatus.ACTIVE, SearchText.normalize(keyword),
			field == null ? "" : field, pageOf(page, size));
		Map<UUID, Long> openRecruitments = openActivities.recruitments(clubs.map(Club::getId).toList()).stream()
			.collect(Collectors.groupingBy(OpenRecruitment::clubId, Collectors.counting()));
		return PageResponse.from(clubs.map(club -> PublicClubCardResponse.from(club,
			openRecruitments.getOrDefault(club.getId(), 0L).intValue())));
	}

	@Transactional(readOnly = true)
	public List<String> publicFields() {
		Collator collator = Collator.getInstance(Locale.of("vi"));
		return clubRepository.findFieldsByStatus(ClubStatus.ACTIVE).stream()
			.sorted(collator::compare)
			.toList();
	}

	@Transactional(readOnly = true)
	public PublicClubProfileResponse publicProfile(UUID clubId) {
		Club club = clubGuard.active(clubId);
		List<UUID> ownId = List.of(clubId);
		return PublicClubProfileResponse.from(club, openActivities.recruitments(ownId), publicNews.latest(clubId),
			openActivities.events(ownId), clubEvents.ongoingActivities(clubId));
	}

	private static ClubDirectoryEntryResponse entry(Club club, MembershipView membership) {
		MyClubMembershipResponse mine = membership == null
			? null
			: new MyClubMembershipResponse(membership.status().name(), null, null);
		List<String> actions = membership == null && !club.isDissolved() ? List.of(REQUEST_TO_JOIN) : List.of();
		boolean member = membership != null && membership.canAccessClub();
		return ClubDirectoryEntryResponse.from(club, member, mine, actions);
	}

	private static PageRequest pageOf(int page, int size) {
		return PageRequest.of(Math.clamp(page, 0, MAX_PAGE), Math.clamp(size, 1, MAX_SIZE));
	}

}
