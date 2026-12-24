package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SeedMediaLoaderTest {

	@Mock
	private FileStorage fileStorage;

	@Test
	void uploadsBundledDemoImageFromClasspath() {
		UUID ownerId = UUID.randomUUID();
		UUID fileId = UUID.randomUUID();
		when(fileStorage.store(eq(FileCategory.CLUB_LOGO), eq(ownerId), eq("image/jpeg"), eq("guitarLogo.jpg"), any()))
			.thenReturn(fileId);

		Optional<UUID> stored = new SeedMediaLoader(fileStorage)
			.uploadMedia(FileCategory.CLUB_LOGO, ownerId, "clubs/guitarLogo.jpg");

		assertThat(stored).contains(fileId);
	}

	@Test
	void skipsSubsequentUploadsAfterStorageFailure() {
		UUID ownerId = UUID.randomUUID();
		when(fileStorage.store(any(), any(), any(), any(), any()))
			.thenThrow(new IllegalStateException("S3 offline"));

		SeedMediaLoader loader = new SeedMediaLoader(fileStorage);

		assertThat(loader.uploadTextDocument(FileCategory.DOCUMENT, ownerId, "a.txt", "hello")).isEmpty();
		assertThat(loader.uploadTextDocument(FileCategory.DOCUMENT, ownerId, "b.txt", "world")).isEmpty();
		verify(fileStorage, times(3)).store(any(), any(), any(), any(), any());
	}

}
