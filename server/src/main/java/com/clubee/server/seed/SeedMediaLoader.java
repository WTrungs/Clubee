package com.clubee.server.seed;

import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class SeedMediaLoader {

	private static final Logger log = LoggerFactory.getLogger(SeedMediaLoader.class);

	private static final int MAX_ATTEMPTS = 3;

	private static final long RETRY_DELAY_MS = 400L;

	private final FileStorage fileStorage;

	private volatile boolean storageUnavailable;

	public SeedMediaLoader(FileStorage fileStorage) {
		this.fileStorage = fileStorage;
	}

	public Optional<UUID> uploadMedia(FileCategory category, UUID ownerAccountId, String relativePath) {
		if (storageUnavailable) {
			return Optional.empty();
		}
		ClassPathResource resource = new ClassPathResource("seed/media/" + relativePath);
		if (!resource.exists()) {
			log.warn("Không tìm thấy tệp mẫu seed/media/{}", relativePath);
			return Optional.empty();
		}
		byte[] bytes;
		try (InputStream stream = resource.getInputStream()) {
			bytes = stream.readAllBytes();
		}
		catch (IOException ex) {
			log.warn("Không đọc được tệp mẫu seed/media/{}: {}", relativePath, ex.getMessage());
			return Optional.empty();
		}
		String fileName = relativePath.substring(relativePath.lastIndexOf('/') + 1);
		String contentType = fileName.endsWith(".png") ? "image/png" : "image/jpeg";
		return storeWithRetry(category, ownerAccountId, contentType, fileName, bytes);
	}

	public Optional<UUID> uploadTextDocument(FileCategory category, UUID ownerAccountId, String fileName,
		String content) {
		if (storageUnavailable) {
			return Optional.empty();
		}
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		return storeWithRetry(category, ownerAccountId, "text/plain", fileName, bytes);
	}

	private Optional<UUID> storeWithRetry(FileCategory category, UUID ownerAccountId, String contentType,
		String originalName, byte[] content) {
		RuntimeException last = null;
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			try {
				return Optional.of(fileStorage.store(category, ownerAccountId, contentType, originalName, content));
			}
			catch (RuntimeException ex) {
				last = ex;
				if (attempt < MAX_ATTEMPTS) {
					sleep(RETRY_DELAY_MS);
				}
			}
		}
		storageUnavailable = true;
		log.warn("Bỏ qua upload tệp mẫu {} vì kho lưu trữ S3/SeaweedFS chưa sẵn sàng: {}", originalName,
			last != null ? last.getMessage() : "unknown");
		return Optional.empty();
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

}
