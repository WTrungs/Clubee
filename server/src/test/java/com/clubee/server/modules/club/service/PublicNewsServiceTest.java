package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.BODY;
import static com.clubee.server.modules.club.service.NewsFixtures.NEWS_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.PUBLISHED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.club.dto.PublicNewsDetailResponse;
import com.clubee.server.modules.club.dto.PublicNewsSummaryResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.NewsStatus;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class PublicNewsServiceTest {

	private static final String NEWS = NEWS_ID.toString();

	private static final UUID FILE_ID = UUID.randomUUID();

	private static final StoredFileContent IMAGE = new StoredFileContent("image/png", new byte[] {1, 2, 3});

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private ClubNewsRepository newsRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private FileStorage fileStorage;

	private final Club club = ClubFixtures.club();

	private PublicNewsService service;

	@BeforeEach
	void setUp() {
		service = new PublicNewsService(new ClubGuard(clubRepository, membershipQuery),
			new NewsGate(clubRepository, newsRepository, membershipQuery, clubAccess), newsRepository, clubAccess,
			new ClubImageFiles(fileStorage));
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		lenient().when(fileStorage.load(FileCategory.CLUB_NEWS_IMAGE, FILE_ID)).thenReturn(IMAGE);
	}

	@Test
	void listAndLatestOnlyAskForPublishedNews() {
		ClubNews news = stored(NewsStatus.PUBLISHED);
		when(newsRepository.search(CLUB_ID, List.of(NewsStatus.PUBLISHED), "", PageRequest.of(2, 12)))
			.thenReturn(new PageImpl<>(List.of(news)));
		when(newsRepository.search(CLUB_ID, List.of(NewsStatus.PUBLISHED), "", PageRequest.of(0, 6)))
			.thenReturn(new PageImpl<>(List.of(news)));

		PageResponse<PublicNewsSummaryResponse> page = service.list(CLUB_ID, 2);

		assertThat(page.content()).containsExactlyElementsOf(service.latest(CLUB_ID));
		assertThat(page.content().getFirst().id()).isEqualTo(NEWS);
		assertThat(page.content().getFirst().publishedAt()).isEqualTo(PUBLISHED_AT);
	}

	@Test
	void publishedNewsIsReturnedAsWritten() {
		stored(NewsStatus.PUBLISHED);

		PublicNewsDetailResponse shown = service.get(CLUB_ID, NEWS);

		assertThat(shown.body()).isEqualTo(BODY);
		assertThat(shown.clubId()).isEqualTo(CLUB_ID.toString());
		assertThat(shown.clubName()).isEqualTo(club.getName());
		assertThat(shown.imageUrl()).endsWith("/news/" + NEWS + "/image?v=" + FILE_ID);
	}

	@ParameterizedTest
	@EnumSource(value = NewsStatus.class, names = {"DRAFT", "HIDDEN"})
	void unpublishedNewsIsNotFound(NewsStatus status) {
		stored(status);

		assertCode(() -> service.get(CLUB_ID, NEWS), ErrorCode.NEWS_NOT_FOUND);
		assertCode(() -> service.get(CLUB_ID, "none"), ErrorCode.NEWS_NOT_FOUND);
	}

	@ParameterizedTest
	@EnumSource(value = ClubStatus.class, names = {"SUSPENDED", "DISSOLVED"})
	void newsOfInactiveClubIsClosedToThePublic(ClubStatus status) {
		stored(NewsStatus.PUBLISHED);
		club.changeStatus(status);

		assertCode(() -> service.list(CLUB_ID, 0), ErrorCode.CLUB_NOT_FOUND);
		assertCode(() -> service.get(CLUB_ID, NEWS), ErrorCode.CLUB_NOT_FOUND);
		assertCode(() -> service.image(CLUB_ID, NEWS, null), ErrorCode.CLUB_NOT_FOUND);
		assertCode(() -> service.image(CLUB_ID, NEWS, ACCOUNT_ID), ErrorCode.CLUB_NOT_FOUND);

		viewerIsMember();
		assertThat(service.image(CLUB_ID, NEWS, ACCOUNT_ID)).isSameAs(IMAGE);
	}

	@Test
	void imageOfPublishedNewsIsOpenToEveryone() {
		ClubNews news = stored(NewsStatus.PUBLISHED);

		assertThat(service.image(CLUB_ID, NEWS, null)).isSameAs(IMAGE);
		assertCode(() -> service.image(CLUB_ID, "none", null), ErrorCode.NEWS_NOT_FOUND);

		news.changeImage(null);
		assertCode(() -> service.image(CLUB_ID, NEWS, null), ErrorCode.NOT_FOUND);
	}

	@ParameterizedTest
	@EnumSource(value = NewsStatus.class, names = {"DRAFT", "HIDDEN"})
	void imageOfUnpublishedNewsIsOnlyForItsReaders(NewsStatus status) {
		stored(status);
		viewerIsMember();

		assertCode(() -> service.image(CLUB_ID, NEWS, null), ErrorCode.NEWS_NOT_FOUND);
		assertCode(() -> service.image(CLUB_ID, NEWS, ACCOUNT_ID), ErrorCode.NEWS_NOT_FOUND);

		when(clubAccess.can(CLUB_ID, ACCOUNT_ID, Permission.CLB_04, AccessScope.club())).thenReturn(true);
		assertThat(service.image(CLUB_ID, NEWS, ACCOUNT_ID)).isSameAs(IMAGE);
	}

	private ClubNews stored(NewsStatus status) {
		ClubNews news = NewsFixtures.news(status);
		news.changeImage(FILE_ID);
		lenient().when(newsRepository.findByIdAndClubId(NEWS_ID, CLUB_ID)).thenReturn(Optional.of(news));
		return news;
	}

	private void viewerIsMember() {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(ClubFixtures.membership(MemberStatus.ACTIVE)));
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
