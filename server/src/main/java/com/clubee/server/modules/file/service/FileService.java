package com.clubee.server.modules.file.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.FileStorage;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.file.api.StoredFileView;
import com.clubee.server.modules.file.entity.StoredFile;
import com.clubee.server.modules.file.repository.StoredFileRepository;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FileService implements FileStorage {

	private final StoredFileRepository repository;

	private final ObjectStore objectStore;

	@Override
	public UUID store(FileCategory category, UUID ownerAccountId, String contentType, byte[] content) {
		return store(category, ownerAccountId, contentType, null, content);
	}

	@Override
	public UUID store(FileCategory category, UUID ownerAccountId, String contentType, String originalName,
		byte[] content) {
		byte[] stored = ImageMetadataStripper.strip(contentType, content);
		String key = category.name().toLowerCase(Locale.ROOT) + "/" + UUID.randomUUID();
		objectStore.put(key, contentType, stored);
		return repository.save(StoredFile.of(category, ownerAccountId, contentType, stored.length, key, originalName))
			.getId();
	}

	@Override
	public List<StoredFileView> describe(Collection<UUID> fileIds) {
		if (fileIds.isEmpty()) {
			return List.of();
		}
		return repository.findByIdIn(fileIds).stream()
			.map(file -> new StoredFileView(file.getId(), file.getCategory(), file.getOwnerAccountId(),
				file.getOriginalName(), file.getSizeBytes(), file.getContentType()))
			.toList();
	}

	@Override
	public StoredFileContent load(FileCategory category, UUID fileId) {
		FileDownload file = download(category, fileId);
		return new StoredFileContent(file.contentType(), file.content());
	}

	public FileDownload download(FileCategory category, UUID fileId) {
		StoredFile file = repository.findById(fileId)
			.filter(found -> found.getCategory() == category)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		return new FileDownload(file.getContentType(), objectStore.get(file.getObjectKey()));
	}

}
