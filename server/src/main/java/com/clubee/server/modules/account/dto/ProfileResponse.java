package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.entity.Account;
import java.time.LocalDate;

public record ProfileResponse(
		String fullName,
		String email,
		String pendingEmail,
		String phone,
		LocalDate birthDate,
		String avatarUrl,
		String accountType,
		StudentInfo studentInfo,
		long version) {

	public static ProfileResponse from(Account account, String pendingEmail) {
		return new ProfileResponse(
			account.getFullName(),
			account.getEmail(),
			pendingEmail,
			account.getPhone(),
			account.getBirthDate(),
			account.getAvatarUrl(),
			account.getAccountType().name(),
			account.studentInfo(),
			account.getProfileVersion());
	}

}
