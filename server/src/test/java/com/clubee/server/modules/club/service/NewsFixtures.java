package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.NewsStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

final class NewsFixtures {

	static final UUID NEWS_ID = UUID.randomUUID();

	static final UUID AUTHOR_ID = UUID.randomUUID();

	static final UUID HIDER_ID = UUID.randomUUID();

	static final long VERSION = 2;

	static final Instant PUBLISHED_AT = Instant.parse("2026-01-05T02:00:00Z");

	static final String TITLE = "Đêm nhạc gây quỹ";

	static final String BODY = "Dòng một của <b>tin</b>.\n\nDòng hai của tin.";

	private NewsFixtures() {
	}

	static ClubNews news(NewsStatus status) {
		ClubNews news = ClubNews.draft(ClubFixtures.CLUB_ID, AUTHOR_ID, TITLE, BODY);
		if (status != NewsStatus.DRAFT) {
			news.publish(PUBLISHED_AT);
		}
		if (status == NewsStatus.HIDDEN) {
			news.hide(HIDER_ID, PUBLISHED_AT.plusSeconds(60));
		}
		ReflectionTestUtils.setField(news, "id", NEWS_ID);
		ReflectionTestUtils.setField(news, "version", VERSION);
		return news;
	}

}
