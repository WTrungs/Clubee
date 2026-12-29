package com.clubee.server.modules.club.dto;

import java.util.regex.Pattern;

final class Excerpts {

	private static final int MAX = 160;

	private static final int MIN_WORD_BREAK = 96;

	private static final Pattern BLANKS = Pattern
		.compile("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]+");

	private Excerpts() {
	}

	static String of(String text) {
		String flat = BLANKS.matcher(text).replaceAll(" ").strip();
		if (flat.length() <= MAX) {
			return flat;
		}
		int end = Character.isHighSurrogate(flat.charAt(MAX - 1)) ? MAX - 1 : MAX;
		int space = flat.lastIndexOf(' ', MAX - 1);
		return flat.substring(0, space > MIN_WORD_BREAK ? space : end).stripTrailing() + "…";
	}

}
