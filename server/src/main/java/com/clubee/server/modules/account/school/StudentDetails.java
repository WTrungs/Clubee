package com.clubee.server.modules.account.school;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public record StudentDetails(String studentId, String facultyId, String className) {

	private static final Pattern STUDENT_ID = Pattern.compile("[A-Za-z0-9]{5,20}");

	public StudentDetails {
		studentId = studentId == null ? "" : studentId.strip();
		facultyId = facultyId == null ? "" : facultyId;
		className = className == null ? "" : className;
	}

	public Map<String, String> errors() {
		Map<String, String> errors = new LinkedHashMap<>();
		if (!STUDENT_ID.matcher(studentId).matches()) {
			errors.put("studentId", "validation.student.id.invalid");
		}
		Optional<Faculty> faculty = SchoolCatalog.findFaculty(facultyId);
		if (faculty.isEmpty()) {
			errors.put("facultyId", "validation.student.faculty.invalid");
		}
		else if (!faculty.get().classes().contains(className)) {
			errors.put("className", "validation.student.class.invalid");
		}
		return errors;
	}

	@Override
	public String toString() {
		return "StudentDetails[facultyId=" + facultyId + "]";
	}

}
