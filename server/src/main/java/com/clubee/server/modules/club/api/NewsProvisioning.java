package com.clubee.server.modules.club.api;

import java.time.Instant;
import java.util.UUID;

public interface NewsProvisioning {

	boolean exists(UUID clubId, String title);

	boolean createIfMissing(UUID clubId, UUID authorId, String title, String body, String status,
		Instant publishedAt, UUID hiddenBy, Instant hiddenAt, UUID imageFileId);

}
