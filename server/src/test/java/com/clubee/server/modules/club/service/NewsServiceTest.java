package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLOCK;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.AUTHOR_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.BODY;
import static com.clubee.server.modules.club.service.NewsFixtures.HIDER_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.NEWS_ID;
import static com.clubee.server.modules.club.service.NewsFixtures.PUBLISHED_AT;
import static com.clubee.server.modules.club.service.NewsFixtures.TITLE;
import static com.clubee.server.modules.club.service.NewsFixtures.VERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.dto.NewsDetailResponse;
import com.clubee.server.modules.club.dto.NewsRequest;
import com.clubee.server.modules.club.dto.NewsSummaryResponse;
import com.clubee.server.modules.club.dto.UpdateNewsRequest;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.NewsStatus;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class NewsServiceTest {

	private static final String NEWS = NEWS_ID.toString();

	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

	private static final Set<Permission> BOARD = EnumSet.of(Permission.CLB_04, Permission.CLB_05, Permission.CLB_06,
		Permission.CLB_07);

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private ClubNewsRepository newsRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private FileStorage fileStorage;

	private final Club club = ClubFixtures.club();

	private NewsService service;

	@BeforeEach
	void setUp() {
		service = new NewsService(new NewsGate(clubRepository, newsRepository, membershipQuery, clubAccess),
			newsRepository, new ClubImageFiles(fileStorage), new PersonRefs(accountDirectory), CLOCK);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		lenient().when(newsRepository.saveAndFlush(any())).thenAnswer(invocation -> {
			ClubNews saved = invocation.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", NEWS_ID);
			return saved;
		});
		lenient().when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(AUTHOR_ID, new PersonName(AUTHOR_ID, "Trần Bình")));
		memberIs(MemberStatus.ACTIVE);
		allowed(BOARD);
	}

	@Test
	void membersOnlySeePublishedNews() {
		allowed(Set.of());
		ClubNews news = stored(NewsStatus.PUBLISHED);
		when(newsRepository.search(CLUB_ID, List.of(NewsStatus.PUBLISHED), "dem nhac", PageRequest.of(1, 12)))
			.thenReturn(new PageImpl<>(List.of(news)));

		PageResponse<NewsSummaryResponse> page = service.list(CLUB_ID, ACCOUNT_ID, " Đêm Nhạc ", "DRAFT", 1);

		NewsSummaryResponse row = page.content().getFirst();
		assertThat(row.title()).isEqualTo(TITLE);
		assertThat(row.excerpt()).isEqualTo("Dòng một của <b>tin</b>. Dòng hai của tin.");
		assertThat(row.author().fullName()).isEqualTo("Trần Bình");
		assertThat(row.publishedAt()).isEqualTo(PUBLISHED_AT);
		NewsDetailResponse published = service.get(CLUB_ID, NEWS, ACCOUNT_ID);
		assertThat(published.body()).isEqualTo(BODY);
		assertThat(published.allowedActions()).isEmpty();
	}

	@ParameterizedTest
	@EnumSource(value = NewsStatus.class, names = {"DRAFT", "HIDDEN"})
	void unpublishedNewsIsOnlyForItsReaders(NewsStatus status) {
		stored(status);
		assertThat(service.get(CLUB_ID, NEWS, ACCOUNT_ID).status()).isEqualTo(status.name());

		allowed(EnumSet.of(Permission.CLB_05, Permission.CLB_06, Permission.CLB_07));

		assertCode(() -> service.get(CLUB_ID, NEWS, ACCOUNT_ID), ErrorCode.NEWS_NOT_FOUND);
	}

	@Test
	void boardFiltersByStatusAndIgnoresUnknownOnes() {
		when(newsRepository.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));

		service.list(CLUB_ID, ACCOUNT_ID, null, "HIDDEN", 0);
		verify(newsRepository).search(CLUB_ID, List.of(NewsStatus.HIDDEN), "", PageRequest.of(0, 12));

		service.list(CLUB_ID, ACCOUNT_ID, "x", "hidden", -1);
		service.list(CLUB_ID, ACCOUNT_ID, "y", null, 0);
		List<NewsStatus> all = List.of(NewsStatus.values());
		verify(newsRepository).search(CLUB_ID, all, "x", PageRequest.of(0, 12));
		verify(newsRepository).search(CLUB_ID, all, "y", PageRequest.of(0, 12));
	}

	@Test
	void outsidersAndUnknownClubsAreNotMembers() {
		stored(NewsStatus.PUBLISHED);
		memberIs(MemberStatus.PENDING);

		assertCode(() -> service.list(CLUB_ID, ACCOUNT_ID, null, null, 0), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.get(CLUB_ID, NEWS, ACCOUNT_ID), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.create(CLUB_ID, ACCOUNT_ID, new NewsRequest(null, null)), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.update(CLUB_ID, "none", ACCOUNT_ID, edit(TITLE, BODY, 0)), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.changeImage(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.publish(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.hide(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NOT_A_MEMBER);
		assertCode(() -> service.list(UUID.randomUUID(), ACCOUNT_ID, null, null, 0), ErrorCode.NOT_A_MEMBER);
		verify(newsRepository, never()).saveAndFlush(any());
	}

	@Test
	void createKeepsPlainTextAsDraft() {
		NewsDetailResponse created = service.create(CLUB_ID, ACCOUNT_ID,
			new NewsRequest("  " + TITLE + " ", "\n" + BODY + "\n"));

		assertThat(created.status()).isEqualTo("DRAFT");
		assertThat(created.title()).isEqualTo(TITLE);
		assertThat(created.body()).isEqualTo(BODY);
		assertThat(created.publishedAt()).isNull();
		assertThat(created.imageUrl()).isNull();
		assertThat(created.author().id()).isEqualTo(ACCOUNT_ID.toString());
		assertThat(created.author().fullName()).isEqualTo("Người dùng không còn tồn tại");
		assertThat(created.allowedActions()).containsExactly("EDIT", "PUBLISH");
	}

	@Test
	void createChecksPermissionThenClubThenFields() {
		club.changeStatus(ClubStatus.DISSOLVED);
		allowed(EnumSet.complementOf(EnumSet.of(Permission.CLB_05)));
		assertForbidden(() -> service.create(CLUB_ID, ACCOUNT_ID, new NewsRequest(null, null)));

		allowed(BOARD);
		assertCode(() -> service.create(CLUB_ID, ACCOUNT_ID, new NewsRequest(null, null)), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.SUSPENDED);
		assertFields(() -> service.create(CLUB_ID, ACCOUNT_ID, new NewsRequest(null, null)),
			Map.of("title", "validation.news.title.size", "body", "validation.news.body.size"));
	}

	@Test
	void textLengthsAreCheckedAfterTrimming() {
		assertFields(() -> create(" 1234 ", "b".repeat(20)), Map.of("title", "validation.news.title.size"));
		assertFields(() -> create("a".repeat(151), "b".repeat(20)), Map.of("title", "validation.news.title.size"));
		assertFields(() -> create("12345", " " + "b".repeat(19)), Map.of("body", "validation.news.body.size"));
		assertFields(() -> create("12345", "b".repeat(10_001)), Map.of("body", "validation.news.body.size"));
		assertThat(create("12345", "b".repeat(20)).title()).isEqualTo("12345");
		assertThat(create("a".repeat(150), "b".repeat(10_000)).body()).hasSize(10_000);
	}

	@Test
	void updateChecksNewsPermissionVersionClubThenFields() {
		ClubNews news = stored(NewsStatus.PUBLISHED);
		club.changeStatus(ClubStatus.DISSOLVED);
		allowed(EnumSet.complementOf(EnumSet.of(Permission.CLB_06)));
		assertCode(() -> service.update(CLUB_ID, "none", ACCOUNT_ID, edit("", "", 0)), ErrorCode.NEWS_NOT_FOUND);
		assertCode(() -> service.update(CLUB_ID, UUID.randomUUID().toString(), ACCOUNT_ID, edit("", "", 0)),
			ErrorCode.NEWS_NOT_FOUND);
		assertForbidden(() -> service.update(CLUB_ID, NEWS, ACCOUNT_ID, edit("", "", 0)));

		allowed(BOARD);
		assertThatThrownBy(() -> service.update(CLUB_ID, NEWS, ACCOUNT_ID, edit("", "", VERSION - 1)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VERSION_CONFLICT);
				assertThat(error.getDetailKey()).isEqualTo("error.news.version");
			});
		assertCode(() -> service.update(CLUB_ID, NEWS, ACCOUNT_ID, edit("", "", VERSION)), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.ACTIVE);
		assertCode(() -> service.update(CLUB_ID, NEWS, ACCOUNT_ID, edit("", "", VERSION)), ErrorCode.VALIDATION);
		assertThat(news.getTitle()).isEqualTo(TITLE);
		verify(newsRepository, never()).saveAndFlush(any());
	}

	@ParameterizedTest
	@EnumSource(NewsStatus.class)
	void updateKeepsStatusAndRefreshesSearch(NewsStatus status) {
		ClubNews news = stored(status);

		NewsDetailResponse updated = service.update(CLUB_ID, NEWS, ACCOUNT_ID,
			edit("Giải Cờ Vua", "Nội dung mới đủ hai mươi ký tự.", VERSION));

		assertThat(updated.status()).isEqualTo(status.name());
		assertThat(updated.body()).isEqualTo("Nội dung mới đủ hai mươi ký tự.");
		assertThat(news.getSearchTitle()).isEqualTo("giai co vua");
	}

	@Test
	void publishAndHideKeepTheFirstPublishedAt() {
		ClubNews news = stored(NewsStatus.DRAFT);

		NewsDetailResponse published = service.publish(CLUB_ID, NEWS, ACCOUNT_ID, VERSION);
		assertThat(published.publishedAt()).isEqualTo(CLOCK.instant());
		assertThat(published.allowedActions()).containsExactly("EDIT", "HIDE");

		ReflectionTestUtils.setField(news, "publishedAt", PUBLISHED_AT);
		NewsDetailResponse hidden = service.hide(CLUB_ID, NEWS, ACCOUNT_ID, VERSION);
		assertThat(hidden.status()).isEqualTo("HIDDEN");
		assertThat(hidden.hiddenAt()).isEqualTo(CLOCK.instant());
		assertThat(hidden.hiddenBy().id()).isEqualTo(ACCOUNT_ID.toString());
		assertThat(hidden.allowedActions()).containsExactly("EDIT", "PUBLISH");

		NewsDetailResponse shown = service.publish(CLUB_ID, NEWS, ACCOUNT_ID, VERSION);
		assertThat(shown.status()).isEqualTo("PUBLISHED");
		assertThat(shown.publishedAt()).isEqualTo(PUBLISHED_AT);
		assertThat(shown.hiddenAt()).isNull();
		assertThat(shown.hiddenBy()).isNull();
	}

	@Test
	void publishChecksPermissionVersionClubThenStatus() {
		stored(NewsStatus.PUBLISHED);
		club.changeStatus(ClubStatus.DISSOLVED);
		allowed(EnumSet.complementOf(EnumSet.of(Permission.CLB_07)));
		assertCode(() -> service.publish(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NEWS_NOT_FOUND);
		assertForbidden(() -> service.publish(CLUB_ID, NEWS, ACCOUNT_ID, null));

		allowed(BOARD);
		assertCode(() -> service.publish(CLUB_ID, NEWS, ACCOUNT_ID, null), ErrorCode.VERSION_CONFLICT);
		assertCode(() -> service.publish(CLUB_ID, NEWS, ACCOUNT_ID, VERSION), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.ACTIVE);
		assertCode(() -> service.publish(CLUB_ID, NEWS, ACCOUNT_ID, VERSION), ErrorCode.NEWS_ALREADY_PUBLISHED);
	}

	@ParameterizedTest
	@EnumSource(value = NewsStatus.class, names = {"DRAFT", "HIDDEN"})
	void hideChecksPermissionVersionClubThenStatus(NewsStatus status) {
		stored(status);
		club.changeStatus(ClubStatus.DISSOLVED);
		allowed(EnumSet.complementOf(EnumSet.of(Permission.CLB_07)));
		assertCode(() -> service.hide(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NEWS_NOT_FOUND);
		assertForbidden(() -> service.hide(CLUB_ID, NEWS, ACCOUNT_ID, null));

		allowed(BOARD);
		assertCode(() -> service.hide(CLUB_ID, NEWS, ACCOUNT_ID, VERSION + 1), ErrorCode.VERSION_CONFLICT);
		assertCode(() -> service.hide(CLUB_ID, NEWS, ACCOUNT_ID, VERSION), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.ACTIVE);
		assertCode(() -> service.hide(CLUB_ID, NEWS, ACCOUNT_ID, VERSION), ErrorCode.NEWS_NOT_PUBLISHED);
	}

	@Test
	void changeImageChecksNewsPermissionClubThenFile() {
		stored(NewsStatus.DRAFT);
		club.changeStatus(ClubStatus.DISSOLVED);
		allowed(EnumSet.complementOf(EnumSet.of(Permission.CLB_06)));
		assertCode(() -> service.changeImage(CLUB_ID, "none", ACCOUNT_ID, null), ErrorCode.NEWS_NOT_FOUND);
		assertForbidden(() -> service.changeImage(CLUB_ID, NEWS, ACCOUNT_ID, null));

		allowed(BOARD);
		assertCode(() -> service.changeImage(CLUB_ID, NEWS, ACCOUNT_ID, null), ErrorCode.CLUB_DISSOLVED);

		club.changeStatus(ClubStatus.ACTIVE);
		assertCode(() -> service.changeImage(CLUB_ID, NEWS, ACCOUNT_ID, null), ErrorCode.VALIDATION);
		assertThatThrownBy(() -> service.changeImage(CLUB_ID, NEWS, ACCOUNT_ID, image("tin.gif")))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_FILE);
				assertThat(error.getDetailKey()).isEqualTo("error.club.image.newsType");
			});
		verifyNoInteractions(fileStorage);
	}

	@Test
	void changeImagePointsNewsToTheStoredFile() {
		UUID fileId = UUID.randomUUID();
		stored(NewsStatus.PUBLISHED);
		when(fileStorage.store(FileCategory.CLUB_NEWS_IMAGE, ACCOUNT_ID, "image/png", PNG)).thenReturn(fileId);

		NewsDetailResponse changed = service.changeImage(CLUB_ID, NEWS, ACCOUNT_ID, image("tin.png"));

		assertThat(changed.imageUrl())
			.isEqualTo("/api/v1/public/clubs/" + CLUB_ID + "/news/" + NEWS + "/image?v=" + fileId);
		verify(newsRepository).findByIdAndClubIdForUpdate(NEWS_ID, CLUB_ID);
	}

	@Test
	void actionsFollowPermissionsAndDissolvedClubHasNone() {
		stored(NewsStatus.HIDDEN);
		NewsDetailResponse hidden = service.get(CLUB_ID, NEWS, ACCOUNT_ID);
		assertThat(hidden.allowedActions()).containsExactly("EDIT", "PUBLISH");
		assertThat(hidden.hiddenBy().id()).isEqualTo(HIDER_ID.toString());
		assertThat(hidden.author().fullName()).isEqualTo("Trần Bình");

		allowed(EnumSet.of(Permission.CLB_04, Permission.CLB_07));
		assertThat(service.get(CLUB_ID, NEWS, ACCOUNT_ID).allowedActions()).containsExactly("PUBLISH");

		allowed(BOARD);
		club.changeStatus(ClubStatus.DISSOLVED);
		assertThat(service.get(CLUB_ID, NEWS, ACCOUNT_ID).allowedActions()).isEmpty();
	}

	private ClubNews stored(NewsStatus status) {
		ClubNews news = NewsFixtures.news(status);
		lenient().when(newsRepository.findByIdAndClubId(NEWS_ID, CLUB_ID)).thenReturn(Optional.of(news));
		lenient().when(newsRepository.findByIdAndClubIdForUpdate(NEWS_ID, CLUB_ID)).thenReturn(Optional.of(news));
		return news;
	}

	private void memberIs(MemberStatus status) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(ClubFixtures.membership(status)));
	}

	private void allowed(Set<Permission> permissions) {
		lenient().when(clubAccess.permissionsAt(CLUB_ID, ACCOUNT_ID, AccessScope.club())).thenReturn(permissions);
	}

	private NewsDetailResponse create(String title, String body) {
		return service.create(CLUB_ID, ACCOUNT_ID, new NewsRequest(title, body));
	}

	private static UpdateNewsRequest edit(String title, String body, long version) {
		return new UpdateNewsRequest(title, body, version);
	}

	private static MultipartFile image(String name) {
		return new MockMultipartFile("file", name, "image/png", PNG);
	}

	private static void assertForbidden(Runnable call) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class, error -> {
			assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
			assertThat(error.getDetailKey()).isEqualTo("error.news.forbidden");
		});
	}

	private static void assertFields(Runnable call, Map<String, String> errors) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class, error -> {
			assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION);
			assertThat(error.getFieldErrorKeys()).isEqualTo(errors);
		});
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(code));
	}

}
