package com.clubee.server.modules.club.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "club_news")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClubNews extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(nullable = false, length = 150)
	private String title;

	@Column(nullable = false, length = 10000)
	private String body;

	@Column(name = "search_title", nullable = false)
	private String searchTitle;

	@Column(name = "image_file_id")
	private UUID imageFileId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private NewsStatus status;

	@Column(name = "author_id", nullable = false, updatable = false)
	private UUID authorId;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(name = "hidden_at")
	private Instant hiddenAt;

	@Column(name = "hidden_by")
	private UUID hiddenBy;

	public static ClubNews draft(UUID clubId, UUID authorId, String title, String body) {
		ClubNews news = new ClubNews();
		news.clubId = clubId;
		news.authorId = authorId;
		news.status = NewsStatus.DRAFT;
		news.edit(title, body);
		return news;
	}

	public void edit(String title, String body) {
		this.title = title;
		this.body = body;
		this.searchTitle = SearchText.normalize(title);
	}

	public void changeImage(UUID fileId) {
		imageFileId = fileId;
	}

	public void publish(Instant now) {
		status = NewsStatus.PUBLISHED;
		if (publishedAt == null) {
			publishedAt = now;
		}
		hiddenAt = null;
		hiddenBy = null;
	}

	public void hide(UUID accountId, Instant now) {
		status = NewsStatus.HIDDEN;
		hiddenAt = now;
		hiddenBy = accountId;
	}

	public boolean isPublished() {
		return status == NewsStatus.PUBLISHED;
	}

}
