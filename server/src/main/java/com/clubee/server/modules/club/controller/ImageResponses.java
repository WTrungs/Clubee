package com.clubee.server.modules.club.controller;

import com.clubee.server.common.security.CurrentUser;
import com.clubee.server.modules.file.api.StoredFileContent;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

final class ImageResponses {

	private static final Duration MAX_AGE = Duration.ofDays(30);

	private ImageResponses() {
	}

	static ResponseEntity<byte[]> of(StoredFileContent image) {
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, image.contentType())
			.cacheControl(CacheControl.maxAge(MAX_AGE).cachePrivate())
			.body(image.content());
	}

	static UUID viewerId(CurrentUser user) {
		return user == null ? null : user.id();
	}

}
