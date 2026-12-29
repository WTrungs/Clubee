package com.clubee.server.modules.club.dto;

import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubNews;
import java.time.Instant;

public record PublicNewsDetailResponse(
		String id,
		String title,
		String excerpt,
		String imageUrl,
		Instant publishedAt,
		String body,
		String clubId,
		String clubName) {

	public static PublicNewsDetailResponse from(Club club, ClubNews news) {
		return new PublicNewsDetailResponse(news.getId().toString(), news.getTitle(), Excerpts.of(news.getBody()),
			ClubImageUrls.news(news), news.getPublishedAt(), news.getBody(), club.getId().toString(), club.getName());
	}

}
