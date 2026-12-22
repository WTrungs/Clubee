package com.clubee.server.common.export;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

public final class ExportResponses {

	private static final String FALLBACK_NAME = "tep";

	private ExportResponses() {
	}

	public static ResponseEntity<byte[]> attachment(ExportedFile file) {
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_DISPOSITION, dispositionOf(file.fileName()))
			.cacheControl(CacheControl.noStore())
			.contentType(MediaType.parseMediaType(file.contentType()))
			.body(file.content());
	}

	static String dispositionOf(String fileName) {
		String ascii = Normalizer.normalize(fileName, Normalizer.Form.NFD)
			.replaceAll("[^\\x20-\\x7e]", "")
			.replace("\"", "")
			.replace("\\", "");
		String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A");
		return "attachment; filename=\"" + (ascii.isBlank() ? FALLBACK_NAME : ascii) + "\"; filename*=UTF-8''"
			+ encoded;
	}

}
