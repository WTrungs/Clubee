package com.clubee.server;

import java.util.Locale;

public final class StudentFixtures {

	public static final String FACULTY_ID = "f-se";

	public static final String CLASS_NAME = "KTPM2023.1";

	private StudentFixtures() {
	}

	public static String studentIdOf(String email) {
		return "T%08X".formatted(email.strip().toLowerCase(Locale.ROOT).hashCode());
	}

	public static String fields(String email) {
		return "\"studentId\": \"%s\", \"facultyId\": \"%s\", \"className\": \"%s\"".formatted(studentIdOf(email),
			FACULTY_ID, CLASS_NAME);
	}

}
