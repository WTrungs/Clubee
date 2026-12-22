package com.clubee.server.modules.club.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.club.dto.NewsDetailResponse;
import com.clubee.server.modules.club.dto.NewsRequest;
import com.clubee.server.modules.club.dto.NewsSummaryResponse;
import com.clubee.server.modules.club.dto.PersonRefResponse;
import com.clubee.server.modules.club.dto.UpdateNewsRequest;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.NewsStatus;
import com.clubee.server.modules.club.entity.SearchText;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class NewsService {

	static final int PAGE_SIZE = 12;

	private static final int TITLE_MIN = 5;

	private static final int TITLE_MAX = 150;

	private static final int BODY_MIN = 20;

	private static final int BODY_MAX = 10_000;

	private final NewsGate newsGate;

	private final ClubNewsRepository newsRepository;

	private final ClubImageFiles imageFiles;

	private final PersonRefs personRefs;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<NewsSummaryResponse> list(UUID clubId, UUID accountId, String keyword, String status,
		int page) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		Page<ClubNews> rows = newsRepository.search(clubId, visibleStatuses(viewer, status),
			SearchText.normalize(keyword), Pages.request(page, PAGE_SIZE, Sort.unsorted()));
		Map<UUID, PersonRefResponse> authors = personRefs.of(rows.stream().map(ClubNews::getAuthorId).toList());
		return PageResponse.from(rows.map(news -> NewsSummaryResponse.from(news, authors.get(news.getAuthorId()))));
	}

	@Transactional(readOnly = true)
	public NewsDetailResponse get(UUID clubId, String newsId, UUID accountId) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		ClubNews news = viewer.can(Permission.CLB_04)
			? newsGate.find(clubId, newsId)
			: newsGate.findPublished(clubId, newsId);
		return detail(viewer, news);
	}

	@Transactional
	public NewsDetailResponse create(UUID clubId, UUID accountId, NewsRequest request) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		viewer.require(Permission.CLB_05);
		viewer.requireOpenClub();
		validate(request.title(), request.body());
		ClubNews news = ClubNews.draft(clubId, accountId, request.title(), request.body());
		return detail(viewer, newsRepository.saveAndFlush(news));
	}

	@Transactional
	public NewsDetailResponse update(UUID clubId, String newsId, UUID accountId, UpdateNewsRequest request) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		ClubNews news = newsGate.find(clubId, newsId);
		viewer.require(Permission.CLB_06);
		requireVersion(news, request.version());
		viewer.requireOpenClub();
		validate(request.title(), request.body());
		news.edit(request.title(), request.body());
		return detail(viewer, newsRepository.saveAndFlush(news));
	}

	@Transactional
	public NewsDetailResponse changeImage(UUID clubId, String newsId, UUID accountId, MultipartFile file) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		ClubNews news = newsGate.findForUpdate(clubId, newsId);
		viewer.require(Permission.CLB_06);
		viewer.requireOpenClub();
		news.changeImage(imageFiles.store(ClubImageKind.NEWS, accountId, file));
		return detail(viewer, newsRepository.saveAndFlush(news));
	}

	@Transactional
	public NewsDetailResponse publish(UUID clubId, String newsId, UUID accountId, Long version) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		ClubNews news = newsGate.find(clubId, newsId);
		viewer.require(Permission.CLB_07);
		requireVersion(news, version);
		viewer.requireOpenClub();
		if (news.isPublished()) {
			throw new BusinessException(ErrorCode.NEWS_ALREADY_PUBLISHED);
		}
		news.publish(Instant.now(clock));
		return detail(viewer, newsRepository.saveAndFlush(news));
	}

	@Transactional
	public NewsDetailResponse hide(UUID clubId, String newsId, UUID accountId, Long version) {
		NewsGate.Viewer viewer = newsGate.enter(clubId, accountId);
		ClubNews news = newsGate.find(clubId, newsId);
		viewer.require(Permission.CLB_07);
		requireVersion(news, version);
		viewer.requireOpenClub();
		if (!news.isPublished()) {
			throw new BusinessException(ErrorCode.NEWS_NOT_PUBLISHED);
		}
		news.hide(accountId, Instant.now(clock));
		return detail(viewer, newsRepository.saveAndFlush(news));
	}

	private NewsDetailResponse detail(NewsGate.Viewer viewer, ClubNews news) {
		List<UUID> people = news.getHiddenBy() == null
			? List.of(news.getAuthorId())
			: List.of(news.getAuthorId(), news.getHiddenBy());
		Map<UUID, PersonRefResponse> names = personRefs.of(people);
		return NewsDetailResponse.from(news, names.get(news.getAuthorId()),
			news.getHiddenBy() == null ? null : names.get(news.getHiddenBy()), actionsOn(viewer, news));
	}

	private static List<String> actionsOn(NewsGate.Viewer viewer, ClubNews news) {
		List<String> actions = new ArrayList<>();
		if (viewer.club().isDissolved()) {
			return actions;
		}
		if (viewer.can(Permission.CLB_06)) {
			actions.add("EDIT");
		}
		if (viewer.can(Permission.CLB_07)) {
			actions.add(news.isPublished() ? "HIDE" : "PUBLISH");
		}
		return actions;
	}

	private static List<NewsStatus> visibleStatuses(NewsGate.Viewer viewer, String requested) {
		if (!viewer.can(Permission.CLB_04)) {
			return List.of(NewsStatus.PUBLISHED);
		}
		return Arrays.stream(NewsStatus.values())
			.filter(status -> status.name().equals(requested))
			.findFirst()
			.map(List::of)
			.orElseGet(() -> List.of(NewsStatus.values()));
	}

	private static void requireVersion(ClubNews news, Long requested) {
		ClubGuard.requireVersion(requested, news.getVersion(), "error.news.version");
	}

	private static void validate(String title, String body) {
		new FieldErrors()
			.addIf(title.length() < TITLE_MIN || title.length() > TITLE_MAX, "title", "validation.news.title.size")
			.addIf(body.length() < BODY_MIN || body.length() > BODY_MAX, "body", "validation.news.body.size")
			.throwIfAny();
	}

}
