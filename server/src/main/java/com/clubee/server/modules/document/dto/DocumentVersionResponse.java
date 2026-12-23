package com.clubee.server.modules.document.dto;

import java.time.Instant;

public record DocumentVersionResponse(
		int number,
		String fileName,
		long fileSize,
		String contentType,
		String note,
		DocumentPersonRef uploadedBy,
		Instant uploadedAt,
		boolean current) {

}
