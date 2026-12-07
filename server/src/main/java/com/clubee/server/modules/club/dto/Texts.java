package com.clubee.server.modules.club.dto;

final class Texts {

	private Texts() {
	}

	static String trim(String value) {
		return value == null ? null : value.strip();
	}

	static String trimToEmpty(String value) {
		return value == null ? "" : value.strip();
	}

	static String trimToNull(String value) {
		String trimmed = trimToEmpty(value);
		return trimmed.isEmpty() ? null : trimmed;
	}

}
