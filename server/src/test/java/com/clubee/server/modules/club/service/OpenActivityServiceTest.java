package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.FakeActivitySource.NOW;
import static com.clubee.server.modules.club.service.FakeActivitySource.event;
import static com.clubee.server.modules.club.service.FakeActivitySource.recruitment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.OpenActivity;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.PublicActivity;
import com.clubee.server.modules.club.dto.OpenActivityResponse;
import com.clubee.server.modules.club.dto.PublicActivityResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OpenActivityServiceTest {

	private final Club music = club("CLB Âm nhạc", "Nghệ thuật");

	private final Club chess = club("CLB Cờ vua", "Thể thao");

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubEventQuery clubEvents;

	private final FakeActivitySource events = new FakeActivitySource(OpenActivityType.EVENT);

	private final FakeActivitySource recruitments = new FakeActivitySource(OpenActivityType.RECRUITMENT);

	private OpenActivityService service;

	@BeforeEach
	void setUp() {
		service = new OpenActivityService(clubRepository, new ClubGuard(clubRepository, membershipQuery),
			membershipQuery, new OpenActivityFeed(List.of(events, recruitments)), clubEvents);
		lenient().when(clubRepository.findByStatus(ClubStatus.ACTIVE)).thenReturn(List.of(music, chess));
		events.holds(event(music.getId(), "Đêm nhạc", 5, null), event(chess.getId(), "Giải mùa xuân", 9, 2),
			event(chess.getId(), "Ánh sáng", 6, 4));
		recruitments.holds(recruitment(chess.getId(), "Đợt tuyển tháng 3", 4),
			recruitment(music.getId(), "Bổ sung nhạc công", 1));
	}

	@Test
	void everyOpenActivityIsSortedByDeadline() {
		PageResponse<OpenActivityResponse> page = service.ofAllClubs(search(null, null, null, 0, 0));

		assertThat(names(page)).containsExactly("Bổ sung nhạc công", "Giải mùa xuân", "Ánh sáng", "Đợt tuyển tháng 3",
			"Đêm nhạc");
		assertThat(page.size()).isEqualTo(12);
		assertThat(page.content().get(1)).isInstanceOfSatisfying(OpenActivityResponse.Event.class, event -> {
			assertThat(event.type()).isEqualTo("EVENT");
			assertThat(event.clubId()).isEqualTo(chess.getId().toString());
			assertThat(event.clubName()).isEqualTo("CLB Cờ vua");
			assertThat(event.clubField()).isEqualTo("Thể thao");
			assertThat(event.location()).isNull();
			assertThat(event.registrationDeadline()).isEqualTo(NOW.plus(Duration.ofDays(2)));
		});
		assertThat(page.content().getFirst()).isInstanceOfSatisfying(OpenActivityResponse.Recruitment.class,
			recruitment -> {
				assertThat(recruitment.type()).isEqualTo("RECRUITMENT");
				assertThat(recruitment.departments()).containsExactly("Ban Chuyên môn");
			});
	}

	@Test
	void sameDeadlineFollowsTheVietnameseAlphabet() {
		events.holds(Stream.of("Thả diều", "Đêm nhạc", "Ánh sáng", "Cờ vua", "Ếch xanh", "Bóng đá")
			.map(name -> event(music.getId(), name, 5, null))
			.toArray(OpenActivity[]::new));

		assertThat(names(service.ofAllClubs(search("EVENT", null, null, 0, 12))))
			.containsExactly("Ánh sáng", "Bóng đá", "Cờ vua", "Đêm nhạc", "Ếch xanh", "Thả diều");
	}

	@Test
	void typeKeepsOneSourceAndUnknownTypeKeepsAll() {
		assertThat(names(service.ofAllClubs(search("RECRUITMENT", null, null, 0, 12))))
			.containsExactly("Bổ sung nhạc công", "Đợt tuyển tháng 3");
		assertThat(events.asked).isEmpty();

		assertThat(names(service.ofAllClubs(search("EVENT", null, null, 0, 12)))).hasSize(3);
		assertThat(names(service.ofAllClubs(search("event", null, null, 0, 12)))).hasSize(5);
	}

	@Test
	void keywordMatchesActivityOrClubNameWithoutAccents() {
		assertThat(names(service.ofAllClubs(search(null, null, " DEM NHAC ", 0, 12)))).containsExactly("Đêm nhạc");
		assertThat(names(service.ofAllClubs(search("EVENT", null, "co vua", 0, 12))))
			.containsExactly("Giải mùa xuân", "Ánh sáng");
	}

	@Test
	void fieldMatchesExactly() {
		assertThat(names(service.ofAllClubs(search("EVENT", "Nghệ thuật", null, 0, 12)))).containsExactly("Đêm nhạc");
		assertThat(names(service.ofAllClubs(search("EVENT", "", null, 0, 12)))).hasSize(3);
		assertThat(names(service.ofAllClubs(search(null, "nghệ thuật", null, 0, 12)))).isEmpty();
	}

	@Test
	void pagesAreCutFromTheSortedList() {
		PageResponse<OpenActivityResponse> page = service.ofAllClubs(search(null, null, null, 1, 2));

		assertThat(names(page)).containsExactly("Ánh sáng", "Đợt tuyển tháng 3");
		assertThat(page.totalElements()).isEqualTo(5);
		assertThat(page.totalPages()).isEqualTo(3);
	}

	@Test
	void ownAndPendingClubsAreLeftOut() {
		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID))
			.thenReturn(List.of(membership(chess, MemberStatus.PENDING)));

		assertThat(names(service.ofClubsWithout(ACCOUNT_ID, search(null, null, null, 0, 12))))
			.containsExactly("Bổ sung nhạc công", "Đêm nhạc");
		assertThat(events.asked).containsExactly(Set.of(music.getId()));

		when(membershipQuery.findCurrentByAccount(ACCOUNT_ID)).thenReturn(
			List.of(membership(chess, MemberStatus.PENDING), membership(music, MemberStatus.ON_LEAVE)));
		assertThat(names(service.ofClubsWithout(ACCOUNT_ID, search(null, null, null, 0, 12)))).isEmpty();
	}

	@Test
	void pastActivitiesAreOnlyForActiveClubs() {
		PublicActivity activity = new PublicActivity(UUID.randomUUID(), "Đêm nhạc", "Dòng một.\nDòng hai.", NOW,
			NOW.plusSeconds(60), "ONLINE", "");
		when(clubRepository.findById(music.getId())).thenReturn(Optional.of(music));
		when(clubEvents.pastActivities(music.getId(), 1, 6))
			.thenReturn(new PageImpl<>(List.of(activity), PageRequest.of(1, 6), 7));

		PageResponse<PublicActivityResponse> page = service.past(music.getId(), 1);

		assertThat(page.totalPages()).isEqualTo(2);
		assertThat(page.content()).containsExactly(new PublicActivityResponse(activity.id().toString(), "Đêm nhạc", NOW,
			NOW.plusSeconds(60), "ONLINE", null, "Dòng một. Dòng hai."));

		music.changeStatus(ClubStatus.SUSPENDED);
		assertThatThrownBy(() -> service.past(music.getId(), 0)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_NOT_FOUND));
	}

	private static OpenActivityService.Search search(String type, String field, String keyword, int page, int size) {
		return new OpenActivityService.Search(type, field, keyword, page, size);
	}

	private static List<String> names(PageResponse<OpenActivityResponse> page) {
		return page.content().stream().map(activity -> switch (activity) {
			case OpenActivityResponse.Event event -> event.name();
			case OpenActivityResponse.Recruitment recruitment -> recruitment.name();
		}).toList();
	}

	private static Club club(String name, String field) {
		Club club = Club.found(name, "TT", field, "Dùng để kiểm tra.", ClubFixtures.TODAY);
		ReflectionTestUtils.setField(club, "id", UUID.randomUUID());
		return club;
	}

	private static MembershipView membership(Club club, MemberStatus status) {
		return new MembershipView(UUID.randomUUID(), club.getId(), ACCOUNT_ID, status, ClubFixtures.TODAY);
	}

}
