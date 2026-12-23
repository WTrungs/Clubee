package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static com.clubee.server.modules.club.service.FakeActivitySource.NOW;
import static com.clubee.server.modules.club.service.FakeActivitySource.event;
import static com.clubee.server.modules.club.service.FakeActivitySource.recruitment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.PublicActivity;
import com.clubee.server.modules.club.dto.ClubDirectoryEntryResponse;
import com.clubee.server.modules.club.dto.OpenRecruitmentResponse;
import com.clubee.server.modules.club.dto.PublicActivityResponse;
import com.clubee.server.modules.club.dto.PublicClubProfileResponse;
import com.clubee.server.modules.club.dto.PublicEventSummaryResponse;
import com.clubee.server.modules.club.dto.PublicNewsSummaryResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

@ExtendWith(MockitoExtension.class)
class ClubDirectoryServiceTest {

	private static final String LOGO_URL = "/api/v1/public/clubs/" + CLUB_ID + "/logo?v=";

	private static final String COVER_URL = "/api/v1/public/clubs/" + CLUB_ID + "/cover?v=";

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private PublicNewsService publicNews;

	@Mock
	private ClubEventQuery clubEvents;

	private final FakeActivitySource events = new FakeActivitySource(OpenActivityType.EVENT);

	private final FakeActivitySource recruitments = new FakeActivitySource(OpenActivityType.RECRUITMENT);

	private ClubDirectoryService service;

	private final Club club = ClubFixtures.club();

	private final UUID logoId = UUID.randomUUID();

	private final UUID coverId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		service = new ClubDirectoryService(clubRepository, membershipQuery,
			new ClubGuard(clubRepository, membershipQuery), publicNews,
			new OpenActivityFeed(List.of(events, recruitments)), clubEvents);
		club.changeLogo(logoId);
		club.changeCover(coverId);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		lenient().when(clubRepository.searchDirectory(any(), any(), any(), any()))
			.thenReturn(new PageImpl<>(List.of(club)));
	}

	@Test
	void directoryHidesImagesOfSuspendedClubFromOutsiders() {
		assertImages(entrySeenAs(null), true);

		club.changeStatus(ClubStatus.SUSPENDED);

		assertImages(entrySeenAs(null), false);
		assertImages(entrySeenAs(MemberStatus.PENDING), false);
		assertImages(entrySeenAs(MemberStatus.ACTIVE), true);
	}

	@Test
	void publicProfileOnlyShowsActiveClubs() {
		PublicNewsSummaryResponse news = new PublicNewsSummaryResponse("n1", "Đêm nhạc", "Đoạn đầu.", null,
			Instant.EPOCH);
		when(publicNews.latest(CLUB_ID)).thenReturn(List.of(news));

		PublicClubProfileResponse profile = service.publicProfile(CLUB_ID);

		assertThat(profile.logoUrl()).isEqualTo(LOGO_URL + logoId);
		assertThat(profile.news()).containsExactly(news);

		club.changeStatus(ClubStatus.SUSPENDED);

		assertThatThrownBy(() -> service.publicProfile(CLUB_ID)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND));
	}

	@Test
	void publicProfileListsWhatIsOpenAndOngoing() {
		PublicActivity ongoing = new PublicActivity(UUID.randomUUID(), "Triển lãm", "Dòng một.\nDòng hai.", NOW,
			NOW.plusSeconds(60), "OFFLINE", "Sảnh A");
		events.holds(event(CLUB_ID, "Đêm nhạc", 5, 1), event(CLUB_ID, "Hòa tấu", 2, null));
		recruitments.holds(recruitment(CLUB_ID, "Đợt sau", 4), recruitment(CLUB_ID, "Đợt trước", 3),
			recruitment(UUID.randomUUID(), "CLB khác", 1));
		when(clubEvents.ongoingActivities(CLUB_ID)).thenReturn(List.of(ongoing));

		PublicClubProfileResponse profile = service.publicProfile(CLUB_ID);

		assertThat(profile.guestEvents()).extracting(PublicEventSummaryResponse::name)
			.containsExactly("Hòa tấu", "Đêm nhạc");
		PublicEventSummaryResponse first = profile.guestEvents().getFirst();
		assertThat(first.clubId()).isEqualTo(CLUB_ID.toString());
		assertThat(first.clubName()).isEqualTo(club.getName());
		assertThat(first.location()).isNull();
		assertThat(first.capacity()).isEqualTo(50);
		assertThat(first.seatsLeft()).isEqualTo(12);
		assertThat(profile.openRecruitmentCount()).isEqualTo(2);
		assertThat(profile.openRecruitments()).extracting(OpenRecruitmentResponse::name)
			.containsExactly("Đợt trước", "Đợt sau");
		assertThat(profile.openRecruitments().getFirst().departments()).singleElement()
			.satisfies(department -> {
				assertThat(department.name()).isEqualTo("Ban Chuyên môn");
				assertThat(department.quota()).isEqualTo(5);
			});
		assertThat(profile.ongoingActivities()).containsExactly(new PublicActivityResponse(ongoing.id().toString(),
			"Triển lãm", NOW, NOW.plusSeconds(60), "OFFLINE", "Sảnh A", "Dòng một. Dòng hai."));
	}

	@Test
	void publicClubsCountTheirOpenRecruitments() {
		when(clubRepository.searchByStatus(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(club)));
		assertThat(service.publicClubs(null, null, 0, 12).content().getFirst().openRecruitmentCount()).isZero();

		recruitments.holds(recruitment(CLUB_ID, "Đợt 1", 4), recruitment(CLUB_ID, "Đợt 2", 3));

		assertThat(service.publicClubs(null, null, 0, 12).content().getFirst().openRecruitmentCount()).isEqualTo(2);
		assertThat(events.asked).isEmpty();
	}

	private ClubDirectoryEntryResponse entrySeenAs(MemberStatus status) {
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(status == null ? List.of() : List.of(ClubFixtures.membership(status)));
		return service.directory(ACCOUNT_ID, null, 0, 12).content().getFirst();
	}

	private void assertImages(ClubDirectoryEntryResponse entry, boolean shown) {
		assertThat(entry.logoUrl()).isEqualTo(shown ? LOGO_URL + logoId : null);
		assertThat(entry.coverUrl()).isEqualTo(shown ? COVER_URL + coverId : null);
	}

}
