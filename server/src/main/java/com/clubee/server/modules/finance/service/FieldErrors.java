package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import java.util.LinkedHashMap;
import java.util.Map;

final class FieldErrors {

	private final Map<String, String> errors = new LinkedHashMap<>();

	FieldErrors add(String field, String messageKey) {
		errors.putIfAbsent(field, messageKey);
		return this;
	}

	FieldErrors addIf(boolean condition, String field, String messageKey) {
		return condition ? add(field, messageKey) : this;
	}

	boolean isEmpty() {
		return errors.isEmpty();
	}

	void throwIfAny() {
		if (errors.isEmpty()) {
			return;
		}
		BusinessException exception = new BusinessException(ErrorCode.VALIDATION);
		errors.forEach(exception::withFieldError);
		throw exception;
	}

}
