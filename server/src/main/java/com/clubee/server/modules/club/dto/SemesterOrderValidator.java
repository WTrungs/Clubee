package com.clubee.server.modules.club.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.DateTimeException;
import java.time.MonthDay;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public class SemesterOrderValidator implements ConstraintValidator<SemesterOrder, UpdateClubSettingsRequest> {

	private static final Pattern MONTH_DAY = Pattern.compile("\\d{2}-\\d{2}");

	private static final int NON_LEAP_YEAR = 2001;

	private static final String INVALID = "{validation.settings.semester.invalid}";

	private static final String DUPLICATE = "{validation.settings.semester.duplicate}";

	private static final String SUMMER_ORDER = "{validation.settings.semester.summerOrder}";

	@Override
	public boolean isValid(UpdateClubSettingsRequest request, ConstraintValidatorContext context) {
		Map<String, String> errors = errorsOf(request.semester1Start(), request.semester2Start(),
			request.summerStart());
		if (errors.isEmpty()) {
			return true;
		}
		context.disableDefaultConstraintViolation();
		errors.forEach((field, message) -> context.buildConstraintViolationWithTemplate(message)
			.addPropertyNode(field)
			.addConstraintViolation());
		return false;
	}

	private static Map<String, String> errorsOf(String first, String second, String summer) {
		Map<String, String> errors = new LinkedHashMap<>();
		Integer firstDay = dayOfYear(first);
		Integer secondDay = dayOfYear(second);
		Integer summerDay = dayOfYear(summer);
		if (firstDay == null) {
			errors.put("semester1Start", INVALID);
		}
		if (secondDay == null) {
			errors.put("semester2Start", INVALID);
		}
		if (summer != null && summerDay == null) {
			errors.put("summerStart", INVALID);
		}
		if (!errors.isEmpty()) {
			return errors;
		}
		if (firstDay.equals(secondDay)) {
			errors.put("semester2Start", DUPLICATE);
		}
		else if (summerDay != null) {
			if (summerDay.equals(firstDay) || summerDay.equals(secondDay)) {
				errors.put("summerStart", DUPLICATE);
			}
			else if (offset(secondDay, firstDay) >= offset(summerDay, firstDay)) {
				errors.put("summerStart", SUMMER_ORDER);
			}
		}
		return errors;
	}

	private static int offset(int day, int firstDay) {
		return Math.floorMod(day - firstDay, 365);
	}

	private static Integer dayOfYear(String value) {
		if (value == null || !MONTH_DAY.matcher(value).matches()) {
			return null;
		}
		try {
			MonthDay monthDay = MonthDay.parse("--" + value);
			return "02-29".equals(value) ? null : monthDay.atYear(NON_LEAP_YEAR).getDayOfYear();
		}
		catch (DateTimeException ex) {
			return null;
		}
	}

}
