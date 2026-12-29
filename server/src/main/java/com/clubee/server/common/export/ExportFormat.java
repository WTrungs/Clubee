package com.clubee.server.common.export;

import java.util.Arrays;
import java.util.Optional;

public enum ExportFormat {

	XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
	PDF("pdf", "application/pdf");

	private final String extension;

	private final String contentType;

	ExportFormat(String extension, String contentType) {
		this.extension = extension;
		this.contentType = contentType;
	}

	public String extension() {
		return extension;
	}

	public String contentType() {
		return contentType;
	}

	public static Optional<ExportFormat> parse(String value) {
		return Arrays.stream(values()).filter(format -> format.extension.equals(value)).findFirst();
	}

}
