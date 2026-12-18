package com.clubee.server.modules.finance.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

final class Inputs {

	static final long MAX_AMOUNT = 1_000_000_000L;

	static final int REASON_MIN = 5;

	static final int REASON_MAX = 500;

	private Inputs() {
	}

	static String trim(String value) {
		return value == null ? "" : value.strip();
	}

	static boolean lengthBetween(String value, int min, int max) {
		int length = value.codePointCount(0, value.length());
		return length >= min && length <= max;
	}

	static boolean validAmount(Long amount) {
		return amount != null && amount > 0 && amount <= MAX_AMOUNT;
	}

	static Optional<UUID> uuid(String value) {
		if (value == null) {
			return Optional.empty();
		}
		try {
			return Optional.of(UUID.fromString(value.strip()));
		}
		catch (IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

	static Optional<LocalDate> date(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(LocalDate.parse(value.strip()));
		}
		catch (DateTimeParseException ex) {
			return Optional.empty();
		}
	}

	static <E extends Enum<E>> Optional<E> enumOf(Class<E> type, String value) {
		if (value == null) {
			return Optional.empty();
		}
		return Arrays.stream(type.getEnumConstants()).filter(constant -> constant.name().equals(value)).findFirst();
	}

}
