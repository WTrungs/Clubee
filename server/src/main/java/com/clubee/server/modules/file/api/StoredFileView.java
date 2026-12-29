package com.clubee.server.modules.file.api;

import java.util.UUID;

public record StoredFileView(UUID id, FileCategory category, UUID ownerAccountId, String name, long size,
	String contentType) {
}
