package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.ClubNews;
import java.time.Instant;
import java.util.List;

public record NewsDetailResponse(
		String id,
		String title,
		String excerpt,
		String imageUrl,
		String status,
		PersonRefResponse author,
		Instant publishedAt,
		Instant updatedAt,
		String body,
		Instant createdAt,
		Instant hiddenAt,
		PersonRefResponse hiddenBy,
		List<String> allowedActions,
		long version) {

	public NewsDetailResponse {
		allowedActions = List.copyOf(allowedActions);
	}

	public static NewsDetailResponse from(ClubNews news, PersonRefResponse author, PersonRefResponse hiddenBy,
		List<String> allowedActions) {
		return new NewsDetailResponse(news.getId().toString(), news.getTitle(), Excerpts.of(news.getBody()),
			ClubImageUrls.news(news), news.getStatus().name(), author, news.getPublishedAt(), news.getUpdatedAt(),
			news.getBody(), news.getCreatedAt(), news.getHiddenAt(), hiddenBy, allowedActions, news.getVersion());
	}

}
