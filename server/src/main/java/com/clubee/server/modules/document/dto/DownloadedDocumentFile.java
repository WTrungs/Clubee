package com.clubee.server.modules.document.dto;

public record DownloadedDocumentFile(
		String fileName,
		String contentType,
		byte[] content) {

}
