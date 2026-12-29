package com.clubee.server.modules.document.dto;

public record HideDocumentRequest(
		String reason,
		Long version) {

	public HideDocumentRequest {
		reason = reason == null ? "" : reason.strip();
	}

}
