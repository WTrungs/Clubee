package com.clubee.server.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class MaxBytesValidator implements ConstraintValidator<MaxBytes, CharSequence> {

	private int maxBytes;

	@Override
	public void initialize(MaxBytes annotation) {
		this.maxBytes = annotation.value();
	}

	@Override
	public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
		return value == null || value.toString().getBytes(StandardCharsets.UTF_8).length <= maxBytes;
	}

}
