package com.clubee.server.modules.account.api;

public record StudentInfo(String studentId, String facultyId, String facultyName, String className) {

	@Override
	public String toString() {
		return "StudentInfo[facultyId=" + facultyId + "]";
	}

}
