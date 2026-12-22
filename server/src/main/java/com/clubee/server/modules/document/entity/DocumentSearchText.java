package com.clubee.server.modules.document.entity;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

public final class DocumentSearchText {

	private DocumentSearchText() {
	}

	public static String normalize(String text) {
		if (text == null || text.isBlank()) {
			return "";
		}
		String decomposed = Normalizer.normalize(text.strip(), Normalizer.Form.NFD);
		StringBuilder out = new StringBuilder(decomposed.length());
		for (int i = 0; i < decomposed.length(); i++) {
			char c = decomposed.charAt(i);
			if (Character.getType(c) == Character.NON_SPACING_MARK) {
				continue;
			}
			if (c == 'đ' || c == 'Đ') {
				out.append('d');
			}
			else {
				out.append(c);
			}
		}
		return out.toString().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
	}

	public static String build(String title, String fileName, List<String> tags) {
		String joinedTags = tags == null ? "" : String.join(" ", tags);
		String combined = normalize((title == null ? "" : title) + " " + (fileName == null ? "" : fileName) + " " + joinedTags);
		return combined.length() > 600 ? combined.substring(0, 600) : combined;
	}

}
