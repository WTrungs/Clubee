package com.clubee.server.modules.roster.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;

final class Reasons {

	static final int MIN = 5;

	static final int MAX = 500;

	private Reasons() {
	}

	static String require(String value, String field, String detailKey) {
		String reason = trimmed(value);
		if (reason.length() < MIN || reason.length() > MAX) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail(detailKey)
				.withFieldError(field, "validation.member.reason");
		}
		return reason;
	}

	static String optional(String value, String field, String detailKey) {
		String reason = trimmed(value);
		if (reason.length() > MAX) {
			throw new BusinessException(ErrorCode.VALIDATION).withDetail(detailKey)
				.withFieldError(field, "validation.member.reasonLength");
		}
		return reason.isEmpty() ? null : reason;
	}

	static String trimmed(String value) {
		return value == null ? "" : value.strip();
	}

	static String fitted(String value) {
		if (value.length() <= MAX) {
			return value;
		}
		int end = Character.isHighSurrogate(value.charAt(MAX - 2)) ? MAX - 2 : MAX - 1;
		return value.substring(0, end) + "…";
	}

}
