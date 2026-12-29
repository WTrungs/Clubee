package com.clubee.server.modules.attendance.entity;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AttendanceSearchText {

	private static final Pattern MARKS = Pattern.compile("\\p{M}+");

	private AttendanceSearchText() {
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
