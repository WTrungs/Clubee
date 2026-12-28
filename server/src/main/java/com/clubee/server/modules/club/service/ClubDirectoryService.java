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
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipRecord;
import com.clubee.server.modules.member.api.MembershipRecords;
import java.text.Collator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

	private final MembershipRecords records;

	private final ClubGuard clubGuard;

	private final PublicNewsService publicNews;

	private final OpenActivityFeed openActivities;

	private final ClubEventQuery clubEvents;

	@Transactional(readOnly = true)
	public PageResponse<ClubDirectoryEntryResponse> directory(UUID accountId, String keyword, int page, int size) {
		Map<UUID, MembershipRecord> latest = records.findByAccount(accountId).stream()
			.collect(Collectors.toMap(MembershipRecord::clubId, Function.identity(), (newer, older) -> newer));
		Set<UUID> currentClubs = latest.values().stream()
			.filter(ClubDirectoryService::isCurrent)
			.map(MembershipRecord::clubId)
			.collect(Collectors.toSet());
		return PageResponse.from(clubRepository
			.searchDirectory(ClubStatus.DISSOLVED, currentClubs, SearchText.normalize(keyword), pageOf(page, size))
			.map(club -> entry(club, latest.get(club.getId()))));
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

	private static ClubDirectoryEntryResponse entry(Club club, MembershipRecord latest) {
		boolean canJoin = !isCurrent(latest) && !club.isDissolved();
		boolean member = latest != null && latest.status().onRoster();
		return ClubDirectoryEntryResponse.from(club, member, mine(latest),
			canJoin ? List.of(REQUEST_TO_JOIN) : List.of());
	}

	private static MyClubMembershipResponse mine(MembershipRecord latest) {
		if (latest == null) {
			return null;
		}
		return new MyClubMembershipResponse(latest.status().name(),
			latest.exitKind() == null ? null : latest.exitKind().name(),
			latest.exitKind() == MembershipExit.REJECTED ? latest.leaveReason() : null);
	}

	private static boolean isCurrent(MembershipRecord membership) {
		return membership != null && membership.status() != MemberStatus.LEFT;
	}

	private static PageRequest pageOf(int page, int size) {
		return PageRequest.of(Math.clamp(page, 0, MAX_PAGE), Math.clamp(size, 1, MAX_SIZE));
	}

}
