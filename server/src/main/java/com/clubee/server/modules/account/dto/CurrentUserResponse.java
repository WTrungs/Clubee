package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.entity.Account;
import java.util.List;

public record CurrentUserResponse(
		String id,
		String fullName,
		String email,
		String avatarUrl,
		String accountType,
		List<Object> memberships,
		List<Object> staffEvents) {

	public static CurrentUserResponse from(Account account) {
		return new CurrentUserResponse(
			account.getId().toString(),
			account.getFullName(),
			account.getEmail(),
			account.getAvatarUrl(),
			account.getAccountType().name(),
			List.of(),
			List.of());
	}

}
