package com.clubee.server.modules.account.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Map;

public class ValidStudentValidator implements ConstraintValidator<ValidStudent, RegisterRequest> {

	@Override
	public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
		Map<String, String> errors = request.student().errors();
		if (errors.isEmpty()) {
			return true;
		}
		context.disableDefaultConstraintViolation();
		errors.forEach((field, key) -> context.buildConstraintViolationWithTemplate("{" + key + "}")
			.addPropertyNode(field)
			.addConstraintViolation());
		return false;
	}

}
