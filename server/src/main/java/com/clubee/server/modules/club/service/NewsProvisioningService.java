package com.clubee.server.modules.club.service;

import com.clubee.server.modules.club.api.NewsProvisioning;
import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.repository.ClubNewsRepository;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class NewsProvisioningService implements NewsProvisioning {

	private final ClubNewsRepository newsRepository;

	@Override
	@Transactional(readOnly = true)
	public boolean exists(UUID clubId, String title) {
		return newsRepository.existsByClubIdAndTitle(clubId, title);
	}

	@Override
	@Transactional
	public boolean createIfMissing(UUID clubId, UUID authorId, String title, String body, String status,
		Instant publishedAt, UUID hiddenBy, Instant hiddenAt, UUID imageFileId) {
		if (newsRepository.existsByClubIdAndTitle(clubId, title)) {
			return false;
		}
		ClubNews news = ClubNews.draft(clubId, authorId, title, body);
		if (imageFileId != null) {
			news.changeImage(imageFileId);
		}
		if ("PUBLISHED".equals(status)) {
			news.publish(publishedAt);
		}
		else if ("HIDDEN".equals(status)) {
			news.publish(publishedAt);
			news.hide(hiddenBy, hiddenAt);
		}
		newsRepository.saveAndFlush(news);
		return true;
	}

}
