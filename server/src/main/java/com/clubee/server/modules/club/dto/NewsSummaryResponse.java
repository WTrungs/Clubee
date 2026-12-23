package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.ClubNews;
import java.time.Instant;

public record NewsSummaryResponse(
		String id,
		String title,
		String excerpt,
		String imageUrl,
		String status,
		PersonRefResponse author,
		Instant publishedAt,
		Instant updatedAt) {

	public static NewsSummaryResponse from(ClubNews news, PersonRefResponse author) {
		return new NewsSummaryResponse(news.getId().toString(), news.getTitle(), Excerpts.of(news.getBody()),
			ClubImageUrls.news(news), news.getStatus().name(), author, news.getPublishedAt(), news.getUpdatedAt());
	}

}
