package com.clubee.server.modules.asset.entity;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AssetSearchText {

	private static final Pattern MARKS = Pattern.compile("\\p{M}+");

	private AssetSearchText() {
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

}
