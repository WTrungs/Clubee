package com.clubee.server.modules.file.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FileStorage {

	UUID store(FileCategory category, UUID ownerAccountId, String contentType, byte[] content);

	UUID store(FileCategory category, UUID ownerAccountId, String contentType, String originalName, byte[] content);

	List<StoredFileView> describe(Collection<UUID> fileIds);

}
