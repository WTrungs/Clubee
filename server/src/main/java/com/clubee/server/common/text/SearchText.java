package com.clubee.server.common.text;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SearchText {

	private static final Pattern MARKS = Pattern.compile("\\p{M}+");

	private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");

	private static final Pattern EDGE_DASHES = Pattern.compile("^-+|-+$");

	private SearchText() {
	}

	public static String normalize(String value) {
		if (value == null) {
			return "";
		}
		String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
		return MARKS.matcher(decomposed)
			.replaceAll("")
			.replace('đ', 'd')
			.replace('Đ', 'D')
			.toLowerCase(Locale.ROOT)
			.strip();
	}

	public static String slug(String value) {
		String dashed = NON_SLUG.matcher(normalize(value)).replaceAll("-");
		return EDGE_DASHES.matcher(dashed).replaceAll("");
	}

}
