package com.clubee.server.modules.club.service;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.dto.PersonRefResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class PersonRefs {

	private static final String MISSING_NAME = "Người dùng không còn tồn tại";

	private final AccountDirectory accountDirectory;

	PersonRefs(AccountDirectory accountDirectory) {
		this.accountDirectory = accountDirectory;
	}

	PersonRefResponse of(UUID accountId) {
		PersonName person = accountDirectory.namesOf(List.of(accountId)).get(accountId);
		return new PersonRefResponse(accountId.toString(), person == null ? MISSING_NAME : person.fullName());
	}

}
