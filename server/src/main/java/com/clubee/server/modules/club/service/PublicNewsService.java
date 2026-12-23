package com.clubee.server.modules.club.service;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.modules.club.dto.PublicNewsDetailResponse;
import com.clubee.server.modules.club.dto.PublicNewsSummaryResponse;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.NewsStatus;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.org.api.AccessScope;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.Permission;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PublicNewsService {

	private static final int LATEST = 6;

	private final ClubGuard clubGuard;

	private final NewsGate newsGate;

	private final ClubNewsRepository newsRepository;

	private final ClubAccess clubAccess;

	private final ClubImageFiles imageFiles;

	@Transactional(readOnly = true)
	public PageResponse<PublicNewsSummaryResponse> list(UUID clubId, int page) {
		clubGuard.active(clubId);
		return PageResponse.from(published(clubId, page, NewsService.PAGE_SIZE));
	}

	@Transactional(readOnly = true)
	public PublicNewsDetailResponse get(UUID clubId, String newsId) {
		Club club = clubGuard.active(clubId);
		return PublicNewsDetailResponse.from(club, newsGate.findPublished(clubId, newsId));
	}

	@Transactional(readOnly = true)
	public StoredFileContent image(UUID clubId, String newsId, UUID viewerId) {
		clubGuard.visible(clubId, viewerId);
		ClubNews news = seesUnpublished(clubId, viewerId)
			? newsGate.find(clubId, newsId)
			: newsGate.findPublished(clubId, newsId);
		return imageFiles.load(ClubImageKind.NEWS, news.getImageFileId());
	}

	@Transactional(readOnly = true)
	public List<PublicNewsSummaryResponse> latest(UUID clubId) {
		return published(clubId, 0, LATEST).getContent();
	}

	private boolean seesUnpublished(UUID clubId, UUID viewerId) {
		return viewerId != null && clubAccess.can(clubId, viewerId, Permission.CLB_04, AccessScope.club());
	}

	private Page<PublicNewsSummaryResponse> published(UUID clubId, int page, int size) {
		return newsRepository
			.search(clubId, List.of(NewsStatus.PUBLISHED), "", Pages.request(page, size, Sort.unsorted()))
			.map(PublicNewsSummaryResponse::from);
	}

}
