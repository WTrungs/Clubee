package com.clubee.server.modules.club.service;

import com.clubee.server.modules.file.api.FileCategory;

enum ClubImageKind {

	LOGO(FileCategory.CLUB_LOGO, "error.club.image.logoType"),
	COVER(FileCategory.CLUB_COVER, "error.club.image.coverType"),
	NEWS(FileCategory.CLUB_NEWS_IMAGE, "error.club.image.newsType");

	private final FileCategory category;

	private final String wrongTypeKey;

	ClubImageKind(FileCategory category, String wrongTypeKey) {
		this.category = category;
		this.wrongTypeKey = wrongTypeKey;
	}

	FileCategory category() {
		return category;
	}

	String wrongTypeKey() {
		return wrongTypeKey;
	}

}
