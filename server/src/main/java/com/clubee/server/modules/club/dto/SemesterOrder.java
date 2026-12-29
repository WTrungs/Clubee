package com.clubee.server.modules.club.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SemesterOrderValidator.class)
public @interface SemesterOrder {

	String message() default "{validation.settings.semester.invalid}";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
