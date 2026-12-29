package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.ClubNews;
import java.time.Instant;

public record PublicNewsSummaryResponse(String id, String title, String excerpt, String imageUrl,
	Instant publishedAt) {

	public static PublicNewsSummaryResponse from(ClubNews news) {
		return new PublicNewsSummaryResponse(news.getId().toString(), news.getTitle(), Excerpts.of(news.getBody()),
			ClubImageUrls.news(news), news.getPublishedAt());
	}

}
