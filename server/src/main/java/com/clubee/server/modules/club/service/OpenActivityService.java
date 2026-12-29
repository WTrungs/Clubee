package com.clubee.server.modules.club.service;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.OpenActivity;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.dto.OpenActivityResponse;
import com.clubee.server.modules.club.dto.PublicActivityResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.SearchText;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OpenActivityService {

	private static final int PAGE_SIZE = 12;

	private static final int PAST_PAGE_SIZE = 6;

	public record Search(String type, String field, String keyword, int page, int size) {
	}

	private final ClubRepository clubRepository;

	private final ClubGuard clubGuard;

	private final MembershipQuery membershipQuery;

	private final OpenActivityFeed openActivities;

	private final ClubEventQuery clubEvents;

	@Transactional(readOnly = true)
	public PageResponse<OpenActivityResponse> ofAllClubs(Search search) {
		return find(search, Set.of());
	}

	@Transactional(readOnly = true)
	public PageResponse<OpenActivityResponse> ofClubsWithout(UUID accountId, Search search) {
		return find(search, membershipQuery.findCurrentByAccount(accountId).stream()
			.map(MembershipView::clubId)
			.collect(Collectors.toSet()));
	}

	@Transactional(readOnly = true)
	public PageResponse<PublicActivityResponse> past(UUID clubId, int page) {
		clubGuard.active(clubId);
		return PageResponse.from(clubEvents.pastActivities(clubId, page, PAST_PAGE_SIZE)
			.map(PublicActivityResponse::from));
	}

	private PageResponse<OpenActivityResponse> find(Search search, Set<UUID> ownClubIds) {
		String field = search.field() == null ? "" : search.field();
		Map<UUID, Club> clubs = clubRepository.findByStatus(ClubStatus.ACTIVE).stream()
			.filter(club -> !ownClubIds.contains(club.getId()))
			.filter(club -> field.isEmpty() || club.getField().equals(field))
			.collect(Collectors.toMap(Club::getId, Function.identity()));
		String keyword = SearchText.normalize(search.keyword());
		List<OpenActivity> found = openActivities.open(clubs.keySet(), typeOf(search.type())).stream()
			.filter(activity -> SearchText.normalize(activity.name() + " " + clubs.get(activity.clubId()).getName())
				.contains(keyword))
			.sorted(Comparator.comparing(OpenActivity::deadline)
				.thenComparing(OpenActivity::name, Collator.getInstance(Locale.of("vi")))
				.thenComparing(OpenActivity::id))
			.toList();
		return Pages.slice(found, search.page(), search.size(), PAGE_SIZE,
			activity -> OpenActivityResponse.from(clubs.get(activity.clubId()), activity));
	}

	private static OpenActivityType typeOf(String value) {
		return Arrays.stream(OpenActivityType.values())
			.filter(type -> type.name().equals(value))
			.findFirst()
			.orElse(null);
	}

}
