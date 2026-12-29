package com.clubee.server.common.exception;

import java.util.LinkedHashMap;
import java.util.Map;

public final class FieldErrors {

	private final Map<String, String> errors = new LinkedHashMap<>();

	public FieldErrors add(String field, String messageKey) {
		errors.putIfAbsent(field, messageKey);
		return this;
	}

	public FieldErrors addIf(boolean condition, String field, String messageKey) {
		return condition ? add(field, messageKey) : this;
	}

	public boolean isEmpty() {
		return errors.isEmpty();
	}

	public void throwIfAny() {
		if (errors.isEmpty()) {
			return;
		}
		BusinessException exception = new BusinessException(ErrorCode.VALIDATION);
		errors.forEach(exception::withFieldError);
		throw exception;
	}

}
