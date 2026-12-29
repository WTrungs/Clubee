package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.api.ClubMembershipSummary;
import com.clubee.server.modules.account.api.StaffEventSummary;
import com.clubee.server.modules.account.api.StudentInfo;
import com.clubee.server.modules.account.entity.Account;
import java.util.List;

public record CurrentUserResponse(
		String id,
		String fullName,
		String email,
		String avatarUrl,
		String accountType,
		StudentInfo studentInfo,
		List<ClubMembershipSummary> memberships,
		List<StaffEventSummary> staffEvents) {

	public static CurrentUserResponse from(Account account, List<ClubMembershipSummary> memberships,
		List<StaffEventSummary> staffEvents) {
		return new CurrentUserResponse(
			account.getId().toString(),
			account.getFullName(),
			account.getEmail(),
			account.getAvatarUrl(),
			account.getAccountType().name(),
			account.studentInfo(),
			List.copyOf(memberships),
			List.copyOf(staffEvents));
	}

}
