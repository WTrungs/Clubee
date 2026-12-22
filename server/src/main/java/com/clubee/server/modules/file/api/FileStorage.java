package com.clubee.server.modules.file.api;

import java.util.UUID;

public interface FileStorage {

	UUID store(FileCategory category, UUID ownerAccountId, String contentType, byte[] content);

	StoredFileContent load(FileCategory category, UUID fileId);

}
