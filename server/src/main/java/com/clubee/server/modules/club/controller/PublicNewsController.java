package com.clubee.server.modules.club.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.PublicNewsDetailResponse;
import com.clubee.server.modules.club.dto.PublicNewsSummaryResponse;
import com.clubee.server.modules.club.service.PublicNewsService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/public/clubs/{clubId}/news")
@RequiredArgsConstructor
public class PublicNewsController {

	private final PublicNewsService newsService;

	@GetMapping
	PageResponse<PublicNewsSummaryResponse> list(@PathVariable UUID clubId,
		@RequestParam(defaultValue = "0") int page) {
		return newsService.list(clubId, page);
	}

	@GetMapping("/{newsId}")
	PublicNewsDetailResponse get(@PathVariable UUID clubId, @PathVariable String newsId) {
		return newsService.get(clubId, newsId);
	}

	@GetMapping("/{newsId}/image")
	ResponseEntity<byte[]> image(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId) {
		return ImageResponses.of(newsService.image(clubId, newsId, ImageResponses.viewerId(user)));
	}

}
