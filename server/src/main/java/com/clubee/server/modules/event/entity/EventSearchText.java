package com.clubee.server.modules.event.entity;

import java.text.Normalizer;
import java.util.Locale;

public final class EventSearchText {

	private EventSearchText() {
	}

	public static String normalize(String input) {
		if (input == null || input.isBlank()) {
			return "";
		}
		String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
		String stripped = decomposed.replaceAll("\\p{M}+", "")
			.replace('đ', 'd')
			.replace('Đ', 'd');
		return stripped.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
	}

}
