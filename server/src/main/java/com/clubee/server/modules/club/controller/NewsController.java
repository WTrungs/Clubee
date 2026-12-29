package com.clubee.server.modules.club.controller;

import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.club.dto.NewsDetailResponse;
import com.clubee.server.modules.club.dto.NewsRequest;
import com.clubee.server.modules.club.dto.NewsSummaryResponse;
import com.clubee.server.modules.club.dto.NewsVersionRequest;
import com.clubee.server.modules.club.dto.UpdateNewsRequest;
import com.clubee.server.modules.club.service.NewsService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/clubs/{clubId}/news")
@RequiredArgsConstructor
public class NewsController {

	private final NewsService newsService;

	@GetMapping
	PageResponse<NewsSummaryResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestParam(required = false) String q, @RequestParam(required = false) String status,
		@RequestParam(defaultValue = "0") int page) {
		return newsService.list(clubId, user.id(), q, status, page);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	NewsDetailResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@RequestBody NewsRequest request) {
		return newsService.create(clubId, user.id(), request);
	}

	@GetMapping("/{newsId}")
	NewsDetailResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId) {
		return newsService.get(clubId, newsId, user.id());
	}

	@PatchMapping("/{newsId}")
	NewsDetailResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId, @RequestBody UpdateNewsRequest request) {
		return newsService.update(clubId, newsId, user.id(), request);
	}

	@PostMapping(value = "/{newsId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	NewsDetailResponse changeImage(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId, @RequestParam(name = "file", required = false) MultipartFile file) {
		return newsService.changeImage(clubId, newsId, user.id(), file);
	}

	@PostMapping("/{newsId}/publication")
	NewsDetailResponse publish(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId, @RequestBody NewsVersionRequest request) {
		return newsService.publish(clubId, newsId, user.id(), request.version());
	}

	@PostMapping("/{newsId}/hiding")
	NewsDetailResponse hide(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID clubId,
		@PathVariable String newsId, @RequestBody NewsVersionRequest request) {
		return newsService.hide(clubId, newsId, user.id(), request.version());
	}

}
